package client;

import common.Frame;
import common.FramedConnection;
import common.Mensagens;
import common.Tipos;
import java.net.Socket;
import java.io.IOException;
import java.util.Map;
import java.util.HashMap;
import java.util.Queue;
import java.util.ArrayDeque;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.Condition;
import common.Grafo;
import java.util.List;

public class Cliente {

    public interface NotificacaoListener {
        void aoReceberNotificacao(int idPedido, int tipo, String mensagem);
    }

    private final FramedConnection conexao;
    private final Map<Integer, PedidoPendente> pedidosPendentes;

    // Protege os pedidos, as notificações e o estado da ligação.
    private final ReentrantLock l;

    private int proximoId;
    private final Thread dispatcher;
    private boolean fechado;

    private final Queue<Frame> notificacoes;
    private final Condition temNotificacoes;
    private NotificacaoListener listener;
    private Thread threadNotificacoes;

    // Inicializa a conexão e os mecanismos de sincronização.
    public Cliente(Socket socket) throws IOException {
        this.conexao = new FramedConnection(socket);
        this.pedidosPendentes = new HashMap<>();
        this.l = new ReentrantLock();
        this.proximoId = 1;
        this.fechado = false;

        this.notificacoes = new ArrayDeque<>();
        this.temNotificacoes = l.newCondition();

        this.dispatcher = new Thread(this::executarDispatcher);
        this.dispatcher.start();
    }

    // Recebe mensagens e separa as notificações
    // das respostas aos pedidos pendentes.
    private void executarDispatcher() {
        try {
            while (true) {
                Frame resposta = conexao.receive();

                l.lock();
                try {
                    int tipo = resposta.getTipo();

                    if (tipo == Tipos.BLOQUEADA ||
                        tipo == Tipos.RETOMADA) {

                        notificacoes.add(resposta);
                        temNotificacoes.signal();

                    } else {
                        PedidoPendente pedido =
                            pedidosPendentes.get(resposta.getId());

                        if (pedido != null) {
                            pedido.setResposta(resposta);
                            pedido.getCondicao().signal();
                        }
                    }
                } finally {
                    l.unlock();
                }
            }
        } catch (IOException e) {
            // A ligação terminou.
        } finally {
            l.lock();
            try {
                fechado = true;

                // Acorda todos os pedidos à espera de resposta.
                for (PedidoPendente pedido : pedidosPendentes.values()) {
                    pedido.getCondicao().signalAll();
                }

                // Acorda as threads à espera de notificações.
                temNotificacoes.signalAll();
            } finally {
                l.unlock();
            }

            // Fecha a conexão fora do lock.
            try {
                conexao.close();
            } catch (IOException ignored) {}
        }
    }

    // Espera por uma notificação e retira-a da fila.
    public Frame receberNotificacao()
            throws IOException, InterruptedException {

        l.lock();
        try {
            while (notificacoes.isEmpty() && !fechado) {
                temNotificacoes.await();
            }

            if (notificacoes.isEmpty()) {
                throw new IOException("Conexão fechada");
            }

            return notificacoes.remove();
        } finally {
            l.unlock();
        }
    }

    // Regista (ou remove com null) um listener assíncrono para notificações.
    // As callbacks são invocadas numa thread própria e fora do lock do Cliente.
    public void definirListenerNotificacoes(NotificacaoListener novoListener) {
        l.lock();
        try {
            this.listener = novoListener;
            temNotificacoes.signalAll();
            if (novoListener != null && (threadNotificacoes == null || !threadNotificacoes.isAlive())) {
                threadNotificacoes = new Thread(this::executarNotificacoes, "cliente-notificacoes");
                threadNotificacoes.setDaemon(true);
                threadNotificacoes.start();
            }
        } finally {
            l.unlock();
        }
    }

    private void executarNotificacoes() {
        while (true) {
            Frame n;
            NotificacaoListener cb;
            l.lock();
            try {
                while (notificacoes.isEmpty() && !fechado && listener != null) {
                    temNotificacoes.await();
                }
                if (listener == null || (notificacoes.isEmpty() && fechado)) {
                    return;
                }
                n = notificacoes.remove();
                cb = listener;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } finally {
                l.unlock();
            }

            String mensagem;
            try {
                mensagem = Mensagens.desserializarString(n.getDados());
            } catch (IOException e) {
                mensagem = "";
            }
            cb.aoReceberNotificacao(n.getId(), n.getTipo(), mensagem);
        }
    }

    // Envia um pedido ao servidor e espera pela sua resposta.
    private Frame enviarPedido(int tipo, byte[] dados)
            throws IOException, InterruptedException {

        l.lock();
        int id;
        PedidoPendente pedido;

        try {
            if (fechado) {
                throw new IOException("Conexão fechada");
            }

            id = this.proximoId++;
            pedido = new PedidoPendente(l);

            // Registar antes do envio evita perder uma resposta imediata.
            this.pedidosPendentes.put(id, pedido);

        } finally {
            l.unlock();
        }

        Frame frame = new Frame(id, tipo, dados);

        try {
            // O envio pode bloquear, por isso é feito fora do lock.
            conexao.send(frame);

            l.lock();
            try {
                // A resposta pode já ter chegado antes da espera.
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
                // Remove o pedido mesmo em caso de falha.
                this.pedidosPendentes.remove(id);
            } finally {
                l.unlock();
            }
        }
    }

    // Envia um pedido de registo ao servidor.
    public void registar(String nome, String password, String instituicao)
            throws IOException, InterruptedException {

        byte[] dados =
            Mensagens.serializarCredenciais(nome, password, instituicao);

        Frame resposta = this.enviarPedido(Tipos.REGISTAR, dados);

        if (resposta.getTipo() == Tipos.ERRO) {
            String dados_erro =
                Mensagens.desserializarString(resposta.getDados());

            throw new IOException(dados_erro);
        }
    }

    // Autentica o utilizador e devolve o tipo de sessão.
    public String login(String nome, String password, String instituicao)
            throws IOException, InterruptedException {

        byte[] credenciais =
            Mensagens.serializarCredenciais(nome, password, instituicao);

        Frame resposta = this.enviarPedido(Tipos.LOGIN, credenciais);

        String dados = Mensagens.desserializarString(resposta.getDados());

        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(dados);
        }

        return dados;
    }

    // Solicita ao servidor o registo de um novo agente.
    public void adicionarAgente(String tipo, String host, int porto, int n)
            throws IOException, InterruptedException {

        byte[] dados = Mensagens.serializarPedidoAgente(
            new Mensagens.PedidoAgente(tipo, host, porto, n)
        );

        Frame resposta = this.enviarPedido(Tipos.ADICIONAR_AGENTE, dados);

        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(
                Mensagens.desserializarString(resposta.getDados())
            );
        }
    }

    // Solicita ao servidor a remoção de um agente, esperando pelos RPCs em curso.
    public String removerAgente(String host, int porto)
            throws IOException, InterruptedException {

        byte[] dados = Mensagens.serializarIdAgente(
            new Mensagens.IdAgente(host, porto)
        );

        Frame resposta = this.enviarPedido(Tipos.REMOVER_AGENTE, dados);
        String mensagem = Mensagens.desserializarString(resposta.getDados());

        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(mensagem);
        }

        return mensagem;
    }

    // Solicita ao servidor o início de uma nova janela para um cliente.
    public String novaJanelaCliente(String cliente)
            throws IOException, InterruptedException {

        byte[] dados = Mensagens.serializarString(cliente);
        Frame resposta = this.enviarPedido(Tipos.NOVA_JANELA_CLIENTE, dados);
        String mensagem = Mensagens.desserializarString(resposta.getDados());

        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(mensagem);
        }

        return mensagem;
    }

    // Solicita ao servidor o início de uma nova janela para uma instituição.
    public String novaJanelaInstituicao(String instituicao)
            throws IOException, InterruptedException {

        byte[] dados = Mensagens.serializarString(instituicao);
        Frame resposta = this.enviarPedido(Tipos.NOVA_JANELA_INSTITUICAO, dados);
        String mensagem = Mensagens.desserializarString(resposta.getDados());

        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(mensagem);
        }

        return mensagem;
    }

    // Consulta as tarefas em curso e o consumo de tokens do cliente e da sua instituição.
    public Mensagens.EstadoCliente consultarEstadoCliente()
            throws IOException, InterruptedException {

        Frame resposta = this.enviarPedido(Tipos.ESTADO_CLIENTE, new byte[0]);
        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(Mensagens.desserializarString(resposta.getDados()));
        }
        if (resposta.getTipo() != Tipos.ESTADO) {
            throw new IOException("Resposta inesperada do servidor");
        }
        return Mensagens.desserializarEstadoCliente(resposta.getDados());
    }

    // Consulta o estado global do sistema (apenas administrador).
    public Mensagens.EstadoSistema consultarEstadoSistema()
            throws IOException, InterruptedException {

        Frame resposta = this.enviarPedido(Tipos.ESTADO_SISTEMA, new byte[0]);
        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(Mensagens.desserializarString(resposta.getDados()));
        }
        if (resposta.getTipo() != Tipos.ESTADO) {
            throw new IOException("Resposta inesperada do servidor");
        }
        return Mensagens.desserializarEstadoSistema(resposta.getDados());
    }

    // Fecha a ligação e espera que o dispatcher termine.
    public void close() throws IOException, InterruptedException {
        this.conexao.close();
        this.dispatcher.join();
    }
    // Submete uma tarefa ao servidor e espera pelo resultado.
    public List<String> submeter(Grafo grafo, List<String> inputs)
            throws IOException, InterruptedException {
            
        byte[] dados = Mensagens.serializarPedidoSubmissao(
            new Mensagens.PedidoSubmissao(grafo, inputs)
        );
    
        Frame resposta = this.enviarPedido(Tipos.SUBMETER, dados);
    
        if (resposta.getTipo() == Tipos.ERRO) {
            throw new IOException(
                Mensagens.desserializarString(resposta.getDados())
            );
        }
    
        if (resposta.getTipo() != Tipos.RESULTADO) {
            throw new IOException("Resposta inesperada do servidor");
        }
    
        return Mensagens.desserializarResultado(resposta.getDados());
    }
}