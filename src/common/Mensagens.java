package common;

import java.io.*;

public final class Mensagens {

    private Mensagens() {
        // Construtor privado para evitar instanciamento
    }

    public static byte[] serializarRegisto(String nome, String password, String instituicao) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream dataStream = new DataOutputStream(buffer);

        dataStream.writeUTF(nome);
        dataStream.writeUTF(password);
        dataStream.writeUTF(instituicao);

        return buffer.toByteArray(); // toByteArray() retorna o array de bytes do ByteArrayOutputStream
    }

    public static String[] desserializarRegisto(byte[] dados) throws IOException {
        ByteArrayInputStream buffer = new ByteArrayInputStream(dados);
        DataInputStream dataStream = new DataInputStream(buffer);

        String nome = dataStream.readUTF();
        String password = dataStream.readUTF();
        String instituicao = dataStream.readUTF();

        return new String[]{nome, password, instituicao};
    }
}