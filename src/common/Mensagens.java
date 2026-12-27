package common;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

public final class Mensagens {

    public record PedidoAgente(String tipo, String host, int porto, int numConexoes) {}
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
}