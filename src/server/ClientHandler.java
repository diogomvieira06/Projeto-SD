package server;
import java.net.Socket;
import common.Frame;
import common.FramedConnection;
import common.Tipos;
import common.Mensagens;
import java.io.IOException;

public class ClientHandler implements Runnable {
    
    private final Socket cliente;
    private final GestorUtilizadores gestor;

    public ClientHandler(Socket cliente, GestorUtilizadores gestor) {
        this.cliente = cliente;
        this.gestor = gestor;
    }

    @Override
    public void run() {
        System.out.println("A atender cliente: " + cliente.getInetAddress());

        try {
            FramedConnection fc = new FramedConnection(cliente);
            while(true) {
                Frame frame = fc.receive();
                System.out.println(frame);
                switch(frame.getTipo()) {
                    case Tipos.REGISTAR -> {
                        System.out.println("Pedido de registo recebido");
                        String[] credenciais = Mensagens.desserializarCredenciais(frame.getDados());
                        String nome = credenciais[0];
                        String password = credenciais[1];
                        String instituicao = credenciais[2];
                        System.out.println("Nome: " + nome);
                        System.out.println("Instituicao: " + instituicao);
                    }
                    case Tipos.LOGIN -> {
                        System.out.println("Pedido de login recebido");
                    }
                    default -> {
                        System.out.println("Tipo de pedido desconhecido: " + frame.getTipo());
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Ligação com o cliente terminada: " + e.getMessage());
        } finally {
            try {
                cliente.close();
            } catch (IOException e) {
                System.err.println("Erro ao fechar a ligação com o cliente: " + e.getMessage());
            }
        }
    }
}