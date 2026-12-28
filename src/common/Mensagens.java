package common;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

public final class Mensagens {

    public record PedidoAgente(String tipo, String host, int porto, int numConexoes) {}
    public record IdAgente(String host, int porto) {}
    public record PedidoSubmissao(Grafo grafo, List<String> inputs) {}
    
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
}