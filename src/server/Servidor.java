package server;

import java.io.*;
import java.net.*;

public class Servidor {


    public static void main(String[] args) throws IOException {
        ServerSocket servidor = new ServerSocket(9000); // cria um socket de servidor na porta 9000
        System.out.println("Servidor iniciado na porta 9000");

        GestorUtilizadores gestorUtilizadores = new GestorUtilizadores(); // cria o gestor de utilizadores

        while (true) {
            Socket cliente = servidor.accept(); // bloqueia até que um cliente se ligue
            System.out.println("Cliente conectado: " + cliente.getInetAddress());

            ClientHandler client_Handler = new ClientHandler(cliente, gestorUtilizadores); // cria um novo ClientHandler para o cliente
            Thread t = new Thread(client_Handler);
            t.start();
        }
    }
}