package tests;

import common.Frame;
import common.FramedConnection;
import common.Mensagens;
import common.Tipos;
import java.io.IOException;
import java.net.Socket;

/*
 Cliente "mau" para o cenario 3 (robustez): autentica-se e depois envia
 consultas de estado sem parar, SEM NUNCA LER as respostas.

 Nao usa a classe Cliente, porque o dispatcher dela le tudo o que chega.
 Usa diretamente a FramedConnection.

 O esperado: as respostas enchem os buffers TCP, a thread escritora desta
 sessao no servidor bloqueia, a fila de saida da sessao enche (100) e o
 servidor fecha a ligacao. Os outros clientes nao devem ser afetados.

 Uso:
     java -cp out tests.ClienteMau [maxPedidos]
 (por defeito, no maximo 5 000 000 pedidos)
*/

public class ClienteMau {
    private static final String HOST = "localhost";
    private static final int PORTO = 9000;

    public static void main(String[] args) throws Exception {
        long maxPedidos = args.length >= 1 ? Long.parseLong(args[0]) : 5_000_000L;

        FramedConnection conexao = new FramedConnection(new Socket(HOST, PORTO));
        String nome = "mau" + System.currentTimeMillis();

        // 1. Registar e autenticar: estas duas respostas sao lidas (precisa de estar autenticado)
        conexao.send(new Frame(1, Tipos.REGISTAR, Mensagens.serializarCredenciais(nome, "x", "Maus")));
        Frame r1 = conexao.receive();
        conexao.send(new Frame(2, Tipos.LOGIN, Mensagens.serializarCredenciais(nome, "x", "Maus")));
        Frame r2 = conexao.receive();
        if (r1.getTipo() != Tipos.OK || r2.getTipo() != Tipos.OK) {
            System.out.println("Falha no registo/login: " + Mensagens.desserializarString(r2.getDados()));
            return;
        }
        System.out.println("Cliente mau autenticado como " + nome + ". A enviar consultas sem ler respostas...");

        // 2. Enviar consultas sem parar e NUNCA ler as respostas
        long enviados = 0;
        long inicio = System.nanoTime();
        try {
            for (int id = 3; enviados < maxPedidos; id++) {
                conexao.send(new Frame(id, Tipos.ESTADO_CLIENTE, new byte[0]));
                enviados++;
                if (enviados % 50_000 == 0) {
                    System.out.printf("  %d pedidos enviados (%.1f s)%n", enviados, (System.nanoTime() - inicio) / 1e9);
                }
            }
            System.out.println("Enviou " + enviados + " pedidos sem ser desligado (limite atingido).");
        } catch (IOException e) {
            // O servidor fechou a ligacao: e o comportamento esperado
            System.out.printf("Ligacao fechada pelo servidor apos %d pedidos e %.2f s (%s)%n",
                    enviados, (System.nanoTime() - inicio) / 1e9, e.getMessage());
        } finally {
            try { conexao.close(); } catch (IOException ignored) {}
        }
    }
}