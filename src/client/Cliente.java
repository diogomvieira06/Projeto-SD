package client;

import common.Frame;
import common.FramedConnection;
import java.net.Socket;
import java.io.IOException;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.locks.ReentrantLock;
import common.Mensagens;
import common.Tipos;

public class Cliente {
    private final FramedConnection conexao;
    private final Map<Integer, PedidoPendente> pedidosPendentes;
    // protege o mapa, as respostas, o próximo id e o estado da ligação
    private final ReentrantLock l;
    private int proximoId;
    private final Thread dispatcher;
    private boolean fechado;

    public Cliente(Socket socket) throws IOException {
        this.conexao = new FramedConnection(socket);
        this.pedidosPendentes = new HashMap<>();
        this.l = new ReentrantLock();
        this.proximoId = 1;
        this.fechado = false;
        this.dispatcher = new Thread(this::executarDispatcher);
        this.dispatcher.start();
    }

    // só o dispatcher lê da ligação, pois as respostas podem chegar fora de ordem
    private void executarDispatcher() { 
        try {
            while (true) {
                Frame resposta = conexao.receive();

                l.lock();
                try{
                    PedidoPendente pedido = pedidosPendentes.get(resposta.getId());
                    if (pedido != null) {
                        pedido.setResposta(resposta); 
                        pedido.getCondicao().signal();
                    }

                } finally {
                    l.unlock();
                }

            } 
        } catch (IOException e) {
            l.lock();
            try {
                // acordar todos os pedidos para que detetem a perda da ligação
                this.fechado = true;
                for (PedidoPendente pedido: pedidosPendentes.values()) {
                    pedido.getCondicao().signalAll();
                }
            } finally {
                l.unlock();
            }
        }
    }

    private Frame enviarPedido (int tipo, byte[] dados) throws IOException, InterruptedException {
        l.lock();
        int id;
        PedidoPendente pedido;
        try {
            if (fechado) {
                throw new IOException("Conexão fechada");
            }

            id = this.proximoId++;
            pedido = new PedidoPendente(l);
            // registar antes do envio evita perder uma resposta imediata
            this.pedidosPendentes.put(id, pedido);

        } finally {
            l.unlock();
        }

        Frame frame = new Frame(id, tipo, dados);

        try {
            // o envio pode bloquear, por isso é feito sem o lock do cliente
            conexao.send(frame);

            l.lock();
            try {
                // a resposta pode já ter chegado antes de começarmos a esperar
                while (pedido.getResposta() == null && !fechado) {
                    pedido.getCondicao().await();
        
        
                }
        
                if (pedido.getResposta() == null) {
                    throw new IOException("Conexão fechada sem resposta");
                }
                
                return pedido.getResposta();
    
            } finally {
                l.unlock();
            }
        } finally {
            l.lock();
            try {
                // remover o pedido mesmo se o envio falhar ou a espera for interrompida
                this.pedidosPendentes.remove(id);
            } finally {
                l.unlock();
            }
        }
    }

    public void registar(String nome, String password, String instituicao) throws IOException, InterruptedException {

        byte[] dados = Mensagens.serializarCredenciais(nome, password, instituicao);

        Frame resposta = this.enviarPedido(Tipos.REGISTAR, dados);

        if (resposta.getTipo() == Tipos.ERRO) {
            String dados_erro = Mensagens.desserializarString(resposta.getDados());
            throw new IOException(dados_erro);
        }
    }

    public String login(String nome, String password, String instituicao) throws IOException, InterruptedException {
        byte[] credenciais = Mensagens.serializarCredenciais(nome, password, instituicao);

        Frame resposta = this.enviarPedido(Tipos.LOGIN, credenciais);

        String dados = Mensagens.desserializarString(resposta.getDados());

        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(dados);
        }

        return dados;
    }

    public void adicionarAgente(String tipo, String host, int porto, int n) throws IOException, InterruptedException {
        byte[] dados = Mensagens.serializarPedidoAgente(new Mensagens.PedidoAgente(tipo, host, porto, n));

        Frame resposta = this.enviarPedido(Tipos.ADICIONAR_AGENTE, dados);

        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(Mensagens.desserializarString(resposta.getDados()));
        }
    }

    public void close() throws IOException, InterruptedException {
        // fechar a ligação desbloqueia a leitura do dispatcher antes do join
        this.conexao.close(); 
        this.dispatcher.join();
    }





}