package tests;

import client.Cliente;
import common.Grafo;
import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import ui.LeitorGrafo;

/*
 Programa de carga para a avaliacao de desempenho.

 Simula N clientes, cada um com K threads; cada thread faz M pedidos seguidos
 e mede o tempo de cada um. No fim imprime latencia (media, p50, p95, max),
 debito e erros, mais uma linha CSV para colar numa folha de calculo.

 Uso:
   1) registar agentes (uma vez, depois de lancar o servidor e os agentes):
        java -cp out tests.Carga agentes A:9001:2 B:9002:1 C:9003:1

   2) correr uma experiencia:
        java -cp out tests.Carga <carga> <clientes> <threads> <pedidos> [grafo]

      carga:  consultas  -> so consultas de estado (pedidos leves)
              submeter   -> so submissoes do grafo
              misto      -> 80% consultas + 20% submissoes
      grafo:  ficheiro do grafo (por defeito grafos/enunciado.txt)

 IMPORTANTE: lancar o servidor com tokens muito altos para nenhuma tarefa bloquear:
        java -cp out server.Servidor 9000 1 1000000000 1000000000
*/

/*
O aquecimento: os primeiros 10% dos pedidos de cada thread não contam. 
Nos primeiros segundos, o Java ainda está a compilar e otimizar o código, e os tempos seriam artificialmente altos. 
A duração usada para o débito também só começa a contar quando todas as threads acabaram de aquecer.
*/
public class Carga {
    private static final String HOST = "localhost";
    private static final int PORTO = 9000;

    public static void main(String[] args) throws Exception {
        if (args.length >= 1 && args[0].equals("agentes")) {
            registarAgentes(Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length < 4) {
            System.err.println("Uso: java -cp out tests.Carga <consultas|submeter|misto> <clientes> <threads> <pedidos> [grafo]");
            System.err.println("     java -cp out tests.Carga agentes A:9001:2 B:9002:1 C:9003:1");
            System.exit(1);
        }

        String carga = args[0];
        int nClientes = Integer.parseInt(args[1]);
        int threadsPorCliente = Integer.parseInt(args[2]);
        int pedidosPorThread = Integer.parseInt(args[3]);
        String ficheiroGrafo = args.length >= 5 ? args[4] : "grafos/enunciado.txt";
        if (!carga.equals("consultas") && !carga.equals("submeter") && !carga.equals("misto")) {
            System.err.println("Carga desconhecida: " + carga);
            System.exit(1);
        }

        Grafo grafo = LeitorGrafo.ler(ficheiroGrafo);
        int aquecimento = Math.max(1, pedidosPorThread / 10);   // pedidos iniciais que nao contam

        // 1. Criar os clientes (cada um com a sua conexao) e autenticar
        long idCorrida = System.currentTimeMillis();            // nomes unicos em cada corrida
        List<Cliente> clientes = new ArrayList<>();
        for (int i = 0; i < nClientes; i++) {
            Cliente c = new Cliente(new Socket(HOST, PORTO));
            String nome = "carga" + idCorrida + "_" + i;
            c.registar(nome, "x", "Carga");
            c.login(nome, "x", "Carga");
            clientes.add(c);
        }

        // 2. Criar as threads. Cada thread guarda os seus proprios tempos:
        //    nao ha estado partilhado durante a medicao, logo nao sao precisos locks.
        int nThreads = nClientes * threadsPorCliente;
        Trabalhador[] trabalhadores = new Trabalhador[nThreads];
        Thread[] threads = new Thread[nThreads];
        for (int i = 0; i < nThreads; i++) {
            Cliente c = clientes.get(i / threadsPorCliente);
            trabalhadores[i] = new Trabalhador(c, carga, grafo, aquecimento, pedidosPorThread, i);
            threads[i] = new Thread(trabalhadores[i], "carga-" + i);
        }

        System.out.println("A correr: carga=" + carga + " clientes=" + nClientes
                + " threads/cliente=" + threadsPorCliente + " pedidos/thread=" + pedidosPorThread
                + " (+" + aquecimento + " de aquecimento) grafo=" + ficheiroGrafo);

        // 3. Arrancar todas e esperar que acabem
        long inicio = System.nanoTime();
        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();
        long fim = System.nanoTime();

        for (Cliente c : clientes) c.close();

        // 4. Juntar os resultados (as threads ja terminaram: o join garante que vemos os seus dados)
        List<Long> latSubmeter = new ArrayList<>();
        List<Long> latConsultas = new ArrayList<>();
        int erros = 0;
        long inicioMedido = 0;
        for (Trabalhador t : trabalhadores) {
            latSubmeter.addAll(t.latSubmeter);
            latConsultas.addAll(t.latConsultas);
            erros += t.erros;
            inicioMedido = Math.max(inicioMedido, t.inicioMedicao);
        }


        // Duracao da fase medida: desde que todas as threads acabaram o aquecimento ate ao fim
        double duracao = (fim - Math.max(inicio, inicioMedido)) / 1e9;
        int total = latSubmeter.size() + latConsultas.size();
        double debito = total / duracao;

        System.out.println("---------------------------------------------");
        System.out.printf("Pedidos medidos: %d   erros: %d   duracao: %.2f s   debito: %.1f pedidos/s%n",
                total, erros, duracao, debito);
        if (!latSubmeter.isEmpty()) {
            System.out.printf("Submeter  (%d): %s   tarefas/s: %.1f%n",
                    latSubmeter.size(), resumo(latSubmeter), latSubmeter.size() / duracao);
        }
        if (!latConsultas.isEmpty()) {
            System.out.printf("Consultas (%d): %s%n", latConsultas.size(), resumo(latConsultas));
        }

        // Linha CSV para a folha de calculo
        List<Long> todas = new ArrayList<>(latSubmeter);
        todas.addAll(latConsultas);
        long[] s = estatisticas(todas);
        System.out.println("CSV;carga;clientes;threads;pedidos;total;erros;duracao_s;debito;media_ms;p50_ms;p95_ms;max_ms");
        System.out.printf("CSV;%s;%d;%d;%d;%d;%d;%.2f;%.1f;%.2f;%.2f;%.2f;%.2f%n",
                carga, nClientes, threadsPorCliente, pedidosPorThread, total, erros, duracao, debito,
                s[0] / 1e6, s[1] / 1e6, s[2] / 1e6, s[3] / 1e6);
        System.exit(0);
    }

    // Faz os pedidos de uma thread e guarda os tempos
    private static class Trabalhador implements Runnable {
        final Cliente cliente;
        final String carga;
        final Grafo grafo;
        final int aquecimento;
        final int pedidos;
        final Random aleatorio;
        final int idThread;

        final List<Long> latSubmeter = new ArrayList<>();
        final List<Long> latConsultas = new ArrayList<>();
        int erros = 0;
        long inicioMedicao = 0;

        Trabalhador(Cliente cliente, String carga, Grafo grafo, int aquecimento, int pedidos, int idThread) {
            this.cliente = cliente;
            this.carga = carga;
            this.grafo = grafo;
            this.aquecimento = aquecimento;
            this.pedidos = pedidos;
            this.idThread = idThread;
            this.aleatorio = new Random(idThread);   // semente fixa: corridas repetiveis
        }

        @Override
        public void run() {
            for (int i = 0; i < aquecimento + pedidos; i++) {
                if (i == aquecimento) {
                    inicioMedicao = System.nanoTime();
                }
                boolean submeter = carga.equals("submeter")
                        || (carga.equals("misto") && aleatorio.nextDouble() < 0.2);

                long t0 = System.nanoTime();
                boolean ok;
                try {
                    if (submeter) {
                        List<String> r = cliente.submeter(grafo, List.of("t" + idThread + "_" + i));
                        ok = !r.isEmpty();
                    } else {
                        cliente.consultarEstadoCliente();
                        ok = true;
                    }
                } catch (IOException e) {
                    ok = false;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                long dt = System.nanoTime() - t0;

                if (i < aquecimento) continue;   // aquecimento: nao conta
                if (!ok) {
                    erros++;
                } else if (submeter) {
                    latSubmeter.add(dt);
                } else {
                    latConsultas.add(dt);
                }
            }
        }
    }

    // {media, p50, p95, max} em nanossegundos
    private static long[] estatisticas(List<Long> tempos) {
        if (tempos.isEmpty()) return new long[]{0, 0, 0, 0};
        long[] v = new long[tempos.size()];
        long soma = 0;
        for (int i = 0; i < v.length; i++) {
            v[i] = tempos.get(i);
            soma += v[i];
        }
        Arrays.sort(v);
        return new long[]{
            soma / v.length,
            v[(int) (0.50 * (v.length - 1))],
            v[(int) (0.95 * (v.length - 1))],
            v[v.length - 1]
        };
    }

    private static String resumo(List<Long> tempos) {
        long[] s = estatisticas(tempos);
        return String.format("media %.2f ms | p50 %.2f ms | p95 %.2f ms | max %.2f ms",
                s[0] / 1e6, s[1] / 1e6, s[2] / 1e6, s[3] / 1e6);
    }

    // Regista agentes como admin: tipo:porto:N (host localhost)
    private static void registarAgentes(String[] specs) throws Exception {
        Cliente admin = new Cliente(new Socket(HOST, PORTO));
        admin.login("admin", "admin", "");
        for (String spec : specs) {
            String[] p = spec.split(":");
            String tipo = p[0];
            int porto = Integer.parseInt(p[1]);
            int n = Integer.parseInt(p[2]);
            try {
                admin.adicionarAgente(tipo, HOST, porto, n);
                System.out.println("Agente registado: " + tipo + " em " + HOST + ":" + porto + " (N=" + n + ")");
            } catch (IOException e) {
                System.out.println("Erro ao registar " + spec + ": " + e.getMessage());
            }
        }
        admin.close();
    }
}