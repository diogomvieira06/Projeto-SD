package server;

import common.Frame;
import common.FramedConnection;
import java.io.IOException;
import java.net.Socket;
import java.util.Queue;
import java.util.ArrayDeque;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.Condition;

public class SessaoCliente {

    private final FramedConnection conexao;
    private final Queue<Frame> fila;
    private final ReentrantLock l;
    private final Condition temMensagens; // Condição para sinalizar a thread escritora quando existem mensagens na fila
    private static final int CAPACIDADE_FILA = 100;

    private Thread escritor;
    private boolean fechada;

    // Inicializa a conexão, a fila de mensagens e os mecanismos da sessao
    public SessaoCliente(Socket socket) throws IOException {
        this.conexao = new FramedConnection(socket);
        this.fila = new ArrayDeque<>();
        this.l = new ReentrantLock();
        this.temMensagens = l.newCondition();
        this.escritor = null;
        this.fechada = false;
    }

    // Recebe um frame através da conexão TCP.
    public Frame receber() throws IOException {
        return conexao.receive();
    }

    // Adiciona um frame à fila de respostas.
    // Se a fila estiver cheia, encerra a sessão.
    public void enviar(Frame frame) throws IOException {
        l.lock();
        try {
            if (fechada) {
                throw new IOException("Sessao fechada");
            }

            if (fila.size() < CAPACIDADE_FILA) {
                fila.add(frame);
                temMensagens.signal();
                return;
            }
        } finally {
            l.unlock();
        }

        // Fecha a sessão fora do lock se a fila estiver cheia.
        fechar();
        throw new IOException("Fila de respostas cheia");
    }

    // Cria e inicia a thread responsável pelo envio das mensagens.
    public void iniciarEscritor() {
        escritor = new Thread(this::executarEscritor); // A thread executa o método executarEscritor() da própria classe SessaoCliente
        escritor.start();
    }

    // Retira frames da fila e envia-os pelo socket.
    // Quando a fila está vazia, espera até receber uma mensagem
    // ou até a sessão ser fechada.
    private void executarEscritor() {
        try {
            while (true) {
                Frame frame;

                l.lock();
                try {
                    // Espera enquanto não existem mensagens
                    // e a sessão permanece aberta.
                    while (fila.isEmpty() && !fechada) {
                        temMensagens.await();
                    }

                    // Termina a thread se a sessão estiver fechada.
                    if (fechada) {
                        return;
                    }

                    frame = fila.remove();
                } finally {
                    l.unlock();
                }

                conexao.send(frame);
            }
        } catch (IOException e) {
            System.err.println("Erro no envio: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            fechar();
        }
    }

    // Encerra a sessão, elimina as mensagens pendentes,
    // acorda a thread escritora e fecha a conexão TCP.
    public void fechar() {
        l.lock();
        try {
            if (fechada) {
                return;
            }

            fechada = true;
            fila.clear();
            temMensagens.signalAll();
        } finally {
            l.unlock();
        }

        try {
            conexao.close();
        } catch (IOException e) {
            System.err.println("Erro ao fechar: " + e.getMessage());
        }
    }

    // Espera que a thread escritora termine.
    public void aguardarEscritor() {
        if (escritor != null) {
            try {
                escritor.join();
            } catch (InterruptedException e) {
                System.err.println("Espera interrompida");
            }
        }
    }
}