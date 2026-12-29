package common;

import java.io.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Mensagens {

    public record PedidoAgente(String tipo, String host, int porto, int numConexoes) {}
    public record IdAgente(String host, int porto) {}
    public record PedidoSubmissao(Grafo grafo, List<String> inputs) {}
    public record InfoTarefaMsg(int idPedido, String cliente, String instituicao,
                                String estado, int concluidas, int total, int bloqueadas) {}
    public record InfoAgenteMsg(String tipo, String host, int porto, int maxConcorrentes,
                                int ocupadas, int livres, String estado) {}
    public record EstadoCliente(int custoEtapa, int usadoCliente, int limiteCliente,
                                int usadoInstituicao, int limiteInstituicao,
                                List<InfoTarefaMsg> tarefas) {
        public EstadoCliente {
            tarefas = List.copyOf(tarefas);
        }
    }
    public record EstadoSistema(int custoEtapa, int limiteCliente, int limiteInstituicao,
                                int pedidosEmEspera, List<InfoAgenteMsg> agentes,
                                List<InfoTarefaMsg> tarefas,
                                Map<String, Integer> consumoClientes,
                                Map<String, Integer> consumoInstituicoes) {
        public EstadoSistema {
            agentes = List.copyOf(agentes);
            tarefas = List.copyOf(tarefas);
            consumoClientes = Map.copyOf(consumoClientes);
            consumoInstituicoes = Map.copyOf(consumoInstituicoes);
        }
    }
    
    private Mensagens() {
        // Construtor privado para evitar instanciamento
    }

    public static byte[] serializarCredenciais(String nome, String password, String instituicao) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream dataStream = new DataOutputStream(buffer);

        dataStream.writeUTF(nome);
        dataStream.writeUTF(password);
        dataStream.writeUTF(instituicao);

        return buffer.toByteArray(); // toByteArray() retorna o array de bytes do ByteArrayOutputStream
    }

    public static String[] desserializarCredenciais(byte[] dados) throws IOException { 
        ByteArrayInputStream buffer = new ByteArrayInputStream(dados);
        DataInputStream dataStream = new DataInputStream(buffer);

        String nome = dataStream.readUTF();
        String password = dataStream.readUTF();
        String instituicao = dataStream.readUTF();

        return new String[]{nome, password, instituicao};
    }

    //serve para eviar ao agente o pedido de registo do agente
    public static byte[] serializarPedidoAgente(PedidoAgente pedido) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream dataStream = new DataOutputStream(buffer);

        dataStream.writeUTF(pedido.tipo());
        dataStream.writeUTF(pedido.host());
        dataStream.writeInt(pedido.porto());
        dataStream.writeInt(pedido.numConexoes());

        return buffer.toByteArray();
    }

    //serve para receber do agente o pedido de registo do agente
    public static PedidoAgente desserializarPedidoAgente(byte[] dados) throws IOException {
        DataInputStream dataStream = new DataInputStream(new ByteArrayInputStream(dados));

        String tipo = dataStream.readUTF();      
        String host = dataStream.readUTF();
        int porto = dataStream.readInt();
        int numConexoes = dataStream.readInt();

        return new PedidoAgente(tipo, host, porto, numConexoes);
    }

    public static byte[] serializarIdAgente(IdAgente idAgente) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream dataStream = new DataOutputStream(buffer);

        dataStream.writeUTF(idAgente.host());
        dataStream.writeInt(idAgente.porto());

        return buffer.toByteArray();
    }

    public static IdAgente desserializarIdAgente(byte[] dados) throws IOException {
        DataInputStream dataStream = new DataInputStream(new ByteArrayInputStream(dados));

        String host = dataStream.readUTF();
        int porto = dataStream.readInt();

        return new IdAgente(host, porto);
    }

    public static byte[] serializarString(String string) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream dataStream = new DataOutputStream(buffer);

        dataStream.writeUTF(string);

        return buffer.toByteArray();
    }

    public static String desserializarString (byte[] dados) throws IOException{
        ByteArrayInputStream buffer = new ByteArrayInputStream(dados);
        DataInputStream dataStream = new DataInputStream(buffer);

        String string = dataStream.readUTF();

        return string;
    }
    // Serializa o grafo e a lista de inputs da tarefa.
    public static byte[] serializarPedidoSubmissao(PedidoSubmissao pedido)
            throws IOException {

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);

        pedido.grafo().serializar(out);

        out.writeInt(pedido.inputs().size());

        for (String input : pedido.inputs()) {
            out.writeUTF(input);
        }

        return buffer.toByteArray();
    }
    
    // Reconstrói o grafo e os inputs recebidos num pedido de submissão.
    public static PedidoSubmissao desserializarPedidoSubmissao(byte[] dados)
            throws IOException {

        DataInputStream in = new DataInputStream(
            new ByteArrayInputStream(dados)
        );

        Grafo grafo = Grafo.desserializar(in);

        int n = in.readInt();

        if (n < 0) {
            throw new IOException("Numero de inputs invalido");
        }

        List<String> inputs = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            inputs.add(in.readUTF());
        }

        return new PedidoSubmissao(grafo, inputs);
    }
    // Converte o resultado da tarefa num array de bytes.
    public static byte[] serializarResultado(List<String> resultado)
            throws IOException {

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);

        out.writeInt(resultado.size());

        for (String s : resultado) {
            out.writeUTF(s);
        }

        return buffer.toByteArray();
    }
    // Reconstrói a lista de resultados a partir dos bytes recebidos.
    public static List<String> desserializarResultado(byte[] dados)
            throws IOException {
            
        DataInputStream in = new DataInputStream(
            new ByteArrayInputStream(dados)
        );
    
        int n = in.readInt();
    
        if (n < 0) {
            throw new IOException("Numero de resultados invalido");
        }
    
        List<String> resultado = new ArrayList<>();
    
        for (int i = 0; i < n; i++) {
            resultado.add(in.readUTF());
        }
    
        return resultado;
    }

    private static void escreverTarefa(DataOutputStream out, InfoTarefaMsg t) throws IOException {
        out.writeInt(t.idPedido());
        out.writeUTF(t.cliente());
        out.writeUTF(t.instituicao());
        out.writeUTF(t.estado());
        out.writeInt(t.concluidas());
        out.writeInt(t.total());
        out.writeInt(t.bloqueadas());
    }

    private static InfoTarefaMsg lerTarefa(DataInputStream in) throws IOException {
        return new InfoTarefaMsg(
            in.readInt(),
            in.readUTF(),
            in.readUTF(),
            in.readUTF(),
            in.readInt(),
            in.readInt(),
            in.readInt()
        );
    }

    public static byte[] serializarEstadoCliente(EstadoCliente estado) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);

        out.writeInt(estado.custoEtapa());
        out.writeInt(estado.usadoCliente());
        out.writeInt(estado.limiteCliente());
        out.writeInt(estado.usadoInstituicao());
        out.writeInt(estado.limiteInstituicao());
        out.writeInt(estado.tarefas().size());
        for (InfoTarefaMsg t : estado.tarefas()) {
            escreverTarefa(out, t);
        }

        return buffer.toByteArray();
    }

    public static EstadoCliente desserializarEstadoCliente(byte[] dados) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(dados));

        int custoEtapa = in.readInt();
        int usadoCliente = in.readInt();
        int limiteCliente = in.readInt();
        int usadoInstituicao = in.readInt();
        int limiteInstituicao = in.readInt();
        int nTarefas = in.readInt();
        if (nTarefas < 0) throw new IOException("Numero de tarefas invalido");

        List<InfoTarefaMsg> tarefas = new ArrayList<>(nTarefas);
        for (int i = 0; i < nTarefas; i++) {
            tarefas.add(lerTarefa(in));
        }

        return new EstadoCliente(custoEtapa, usadoCliente, limiteCliente, usadoInstituicao, limiteInstituicao, tarefas);
    }

    public static byte[] serializarEstadoSistema(EstadoSistema estado) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);

        out.writeInt(estado.custoEtapa());
        out.writeInt(estado.limiteCliente());
        out.writeInt(estado.limiteInstituicao());
        out.writeInt(estado.pedidosEmEspera());

        out.writeInt(estado.agentes().size());
        for (InfoAgenteMsg a : estado.agentes()) {
            out.writeUTF(a.tipo());
            out.writeUTF(a.host());
            out.writeInt(a.porto());
            out.writeInt(a.maxConcorrentes());
            out.writeInt(a.ocupadas());
            out.writeInt(a.livres());
            out.writeUTF(a.estado());
        }

        out.writeInt(estado.tarefas().size());
        for (InfoTarefaMsg t : estado.tarefas()) {
            escreverTarefa(out, t);
        }

        out.writeInt(estado.consumoClientes().size());
        for (Map.Entry<String, Integer> e : estado.consumoClientes().entrySet()) {
            out.writeUTF(e.getKey());
            out.writeInt(e.getValue());
        }

        out.writeInt(estado.consumoInstituicoes().size());
        for (Map.Entry<String, Integer> e : estado.consumoInstituicoes().entrySet()) {
            out.writeUTF(e.getKey());
            out.writeInt(e.getValue());
        }

        return buffer.toByteArray();
    }

    public static EstadoSistema desserializarEstadoSistema(byte[] dados) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(dados));

        int custoEtapa = in.readInt();
        int limiteCliente = in.readInt();
        int limiteInstituicao = in.readInt();
        int pedidosEmEspera = in.readInt();

        int nAgentes = in.readInt();
        if (nAgentes < 0) throw new IOException("Numero de agentes invalido");
        List<InfoAgenteMsg> agentes = new ArrayList<>(nAgentes);
        for (int i = 0; i < nAgentes; i++) {
            agentes.add(new InfoAgenteMsg(
                in.readUTF(),
                in.readUTF(),
                in.readInt(),
                in.readInt(),
                in.readInt(),
                in.readInt(),
                in.readUTF()
            ));
        }

        int nTarefas = in.readInt();
        if (nTarefas < 0) throw new IOException("Numero de tarefas invalido");
        List<InfoTarefaMsg> tarefas = new ArrayList<>(nTarefas);
        for (int i = 0; i < nTarefas; i++) {
            tarefas.add(lerTarefa(in));
        }

        int nClientes = in.readInt();
        if (nClientes < 0) throw new IOException("Numero de clientes invalido");
        Map<String, Integer> consumoClientes = new HashMap<>();
        for (int i = 0; i < nClientes; i++) {
            consumoClientes.put(in.readUTF(), in.readInt());
        }

        int nInst = in.readInt();
        if (nInst < 0) throw new IOException("Numero de instituicoes invalido");
        Map<String, Integer> consumoInstituicoes = new HashMap<>();
        for (int i = 0; i < nInst; i++) {
            consumoInstituicoes.put(in.readUTF(), in.readInt());
        }

        return new EstadoSistema(custoEtapa, limiteCliente, limiteInstituicao, pedidosEmEspera,
                                 agentes, tarefas, consumoClientes, consumoInstituicoes);
    }
}