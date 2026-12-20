package common;
//recebe uma frame e entrega-a do outro lado da conexao TCP, e vice versa


import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.locks.ReentrantLock;

public class FramedConnection {
    private final Socket socket;
    private final DataInputStream inputStream;
    private final DataOutputStream outputStream;
    private final ReentrantLock lockEnvio;//impede que 2 threads escrevam ao mesmo tempo
    private final ReentrantLock lockRececao;//impede que 2 threads leiam ao mesmo tempo e partam um frame entre si no input stream

    public FramedConnection(Socket socket) throws IOException{
        this.socket = socket;
        this.inputStream = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        this.outputStream = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        this.lockEnvio = new ReentrantLock();
        this.lockRececao = new ReentrantLock();

    }

    //envia uma frame
    public void send(Frame frame) throws IOException {
        byte[] dados = frame.getDados();

        lockEnvio.lock();
        try{
            outputStream.writeInt(frame.getId());
            outputStream.writeInt(frame.getTipo());
            outputStream.writeInt(dados.length);
            outputStream.write(dados);
            outputStream.flush();//serve para garantir que os dados sejam enviados imediatamente
        } finally {
            lockEnvio.unlock();
        }
    }

    //recebe uma frame
    public Frame receive() throws IOException {
        lockRececao.lock();
        try{
            int id = inputStream.readInt();
            int tipo = inputStream.readInt();
            int tamanho = inputStream.readInt();
            if (tamanho < 0) throw new IOException("Tamanho do frame negativo: " + tamanho);

            byte[] dados = new byte[tamanho];
            inputStream.readFully(dados);// readFully garante que lemos todos os bytes do frame, caso contrario o frame pode ficar incompleto
            return new Frame(id, tipo, dados);
        } finally {
            lockRececao.unlock();
        }
    }

    public void close() throws IOException {
        socket.close();
    }
}
