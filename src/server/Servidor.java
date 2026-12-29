package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class Servidor {
    private static final int PORTO_POR_DEFEITO = 9000;
    private static final int T_POR_DEFEITO = 10;
    private static final int LC_POR_DEFEITO = 50;
    private static final int LI_POR_DEFEITO = 100;
    private static final String ADMIN_USER_POR_DEFEITO = "admin";
    private static final String ADMIN_PASS_POR_DEFEITO = "admin";
    

    public static void main(String[] args) throws IOException {
        int porto = args.length >= 1 ? Integer.parseInt(args[0]) : PORTO_POR_DEFEITO;
        int custoEtapa = args.length >= 2 ? Integer.parseInt(args[1]) : T_POR_DEFEITO;
        int limiteCliente = args.length >= 3 ? Integer.parseInt(args[2]) : LC_POR_DEFEITO;
        int limiteInstituicao = args.length >= 4 ? Integer.parseInt(args[3]) : LI_POR_DEFEITO;
        String adminUser = args.length >= 5 ? args[4] : ADMIN_USER_POR_DEFEITO;
        String adminPassword = args.length >= 6 ? args[5] : ADMIN_PASS_POR_DEFEITO;

        GestorInstituicoes gestorInstituicoes = new GestorInstituicoes(limiteInstituicao);
        GestorUtilizadores gestorUtilizadores = new GestorUtilizadores(gestorInstituicoes);
        GestorAgentes gestorAgentes = new GestorAgentes();
        GestorTokens gestorTokens = new GestorTokens(custoEtapa, limiteCliente, limiteInstituicao);
        GestorTarefas gestorTarefas = new GestorTarefas();

        try (ServerSocket servidor = new ServerSocket(porto)) {
            System.out.println("Servidor iniciado na porta " + porto
                    + " (T=" + custoEtapa + ", LC=" + limiteCliente
                    + ", LI=" + limiteInstituicao + ", admin=" + adminUser + ")");

            long contadorClientes = 0;
            while (true) {
                Socket cliente = servidor.accept(); // bloqueia até que um cliente se ligue
                contadorClientes++;
                System.out.println("Cliente conectado: " + cliente.getInetAddress());

                ClientHandler clientHandler = new ClientHandler(
                    cliente, gestorUtilizadores, gestorInstituicoes,
                    gestorAgentes, gestorTokens, gestorTarefas, adminUser, adminPassword);
                Thread t = new Thread(clientHandler, "client-" + contadorClientes);
                t.start();
            }
        }
    }
}