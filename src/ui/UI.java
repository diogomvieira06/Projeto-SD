package ui;

import client.Cliente;
import common.Grafo;
import common.Mensagens;
import common.Tipos;
import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;




public class UI {

    //numera as submissoes desta UI, para indentificar os resultados qnd ha varias tarefas a correr ao mesmo tempo
    private static int contadorTarefas = 0;
    public static void main(String[] args) throws IOException, InterruptedException {
        Scanner scanner = new Scanner(System.in);
        Socket socket = new Socket("localhost", 9000);
        Cliente cliente = new Cliente(socket);
        while (true) {
            System.out.println("==========================\n" +
                                "  ORQUESTRADOR DE TAREFAS\n" +
                                "==========================\n" +
                                "1 - Registar\n" +
                                "2 - Login\n" +
                                "0 - Sair\n" +
                                "==========================\n" +
                                "Opção:");

            String opcoes = scanner.nextLine();
            switch (opcoes) {
                case "1" -> {
                    // Registar
                    System.out.println("Registo:");
                    System.out.print("Nome: ");
                    String nome = scanner.nextLine();
                    System.out.print("Password: ");
                    String password = scanner.nextLine();
                    System.out.print("Instituição: ");
                    String instituicao = scanner.nextLine();

                    try {
                        cliente.registar(nome, password, instituicao);
                        System.out.println("Registo Efetuado!");
                    } catch (IOException e) {
                        System.out.println(e.getMessage());
                    }
                }
                case "2" -> {
                    // Login
                    System.out.println("Login:");
                    System.out.print("Nome: ");
                    String nome = scanner.nextLine();
                    System.out.print("Password: ");
                    String password = scanner.nextLine();
                    System.out.print("Instituição: ");
                    String instituicao = scanner.nextLine();

                    try {
                        String tipo = cliente.login(nome, password, instituicao);
                        if (tipo.equals("ADMIN")) {
                            System.out.println("Login de administrador efetuado!");
                            menuAdmin(cliente, scanner);
                        } else if (tipo.equals("CLIENTE")) {
                            System.out.println("Login de cliente efetuado!");
                            menuCliente(cliente, scanner);
                        }

                        // renovamos a conexão para iniciar uma sessão não autenticada (é mais simples e está conforme as nossas decisões)
                        cliente.close();
                        socket = new Socket("localhost", 9000);
                        cliente = new Cliente(socket);
                    } catch (IOException e) {
                        System.out.println(e.getMessage());
                    }
                }
                case "0" -> {
                    // Sair
                    System.out.println("Escolheu Sair");
                    cliente.close();
                    return;
                }
                default -> {
                    // Opção inválida
                    System.out.println("Opção Inválida");
                }
            }
        }
    }

    private static void menuCliente(Cliente cliente, Scanner scanner) {
        cliente.definirListenerNotificacoes((idPedido, tipo, mensagem) ->
            System.out.println("\n[Notificacao pedido #" + idPedido + "] " + Tipos.nome(tipo) + ": " + mensagem)
        );

        while(true) {
            System.out.println("==========================\n" +
                    "       MENU CLIENTE\n" +
                    "==========================\n" +
                    "1 - Submeter Tarefa\n" +
                    "2 - Consultar Tarefas\n" +
                    "3 - Consultar tokens\n" +
                    "0 - Terminar Sessão\n" +
                    "==========================\n" +
                    "Opção:");
            String opcoes = scanner.nextLine();
            switch (opcoes) {
                case "1" -> {
                    submeterTarefa(cliente, scanner);
                }
                case "2" -> {
                    try {
                        Mensagens.EstadoCliente estado = cliente.consultarEstadoCliente();
                        if (estado.tarefas().isEmpty()) {
                            System.out.println("Nao tem tarefas em curso.");
                        } else {
                            System.out.println("Tarefas em curso:");
                            for (Mensagens.InfoTarefaMsg t : estado.tarefas()) {
                                System.out.println("  Pedido #" + t.idPedido()
                                    + " | estado=" + t.estado()
                                    + " | progresso=" + t.concluidas() + "/" + t.total()
                                    + " | etapas bloqueadas=" + t.bloqueadas());
                            }
                        }
                    } catch (IOException e) {
                        System.out.println("Erro: " + e.getMessage());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                case "3" -> {
                    try {
                        Mensagens.EstadoCliente estado = cliente.consultarEstadoCliente();
                        System.out.println("Custo por etapa (T): " + estado.custoEtapa());
                        System.out.println("Cliente: " + estado.usadoCliente() + "/" + estado.limiteCliente() + " tokens usados");
                        System.out.println("Instituicao: " + estado.usadoInstituicao() + "/" + estado.limiteInstituicao() + " tokens usados");
                    } catch (IOException e) {
                        System.out.println("Erro: " + e.getMessage());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                case "0" -> {
                    System.out.println("Escolheu Terminar Sessão");
                    cliente.definirListenerNotificacoes(null);
                    return;
                }

                default -> {
                    System.out.println("Opção Inválida");

                }

            }
        }

    }

    private static void menuAdmin(Cliente cliente, Scanner scanner) {
        while(true) {
            System.out.println("==========================\n" +
                    "    MENU ADMINISTRADOR\n" +
                    "==========================\n" +
                    "1 - Adicionar Agente\n" +
                    "2 - Remover Agente\n" +
                    "3 - Nova janela de cliente\n" +
                    "4 - Nova janela de instituicao\n" +
                    "5 - Consultar estado do sistema\n" +
                    "0 - Terminar Sessão\n" +
                    "==========================\n" +
                    "Opção:");
            String opcoes = scanner.nextLine();
            switch (opcoes) {
                case "1" -> {
                    System.out.println("Adicionar Agente:");
                    System.out.print("Tipo de etapa (ex: A): ");
                    String tipo = scanner.nextLine().trim();
                    System.out.print("Host [localhost]: ");
                    String host = scanner.nextLine().trim();
                    if (host.isEmpty()) host = "localhost";
                    try {
                        System.out.print("Porto: ");
                        int porto = Integer.parseInt(scanner.nextLine().trim());
                        System.out.print("Numero maximo de etapas concorrentes (N): ");
                        int n = Integer.parseInt(scanner.nextLine().trim());

                        cliente.adicionarAgente(tipo, host, porto, n);
                        System.out.println("Agente registado!");
                    } catch (NumberFormatException e) {
                        System.out.println("O porto e o N tem de ser numeros inteiros");
                    } catch (IOException e) {
                        System.out.println("Erro: " + e.getMessage());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                case "2" -> {
                    System.out.println("Remover Agente:");
                    System.out.print("Host [localhost]: ");
                    String host = scanner.nextLine().trim();
                    if (host.isEmpty()) host = "localhost";
                    try {
                        System.out.print("Porto: ");
                        int porto = Integer.parseInt(scanner.nextLine().trim());
                        String resposta = cliente.removerAgente(host, porto);
                        System.out.println(resposta);
                    } catch (NumberFormatException e) {
                        System.out.println("O porto tem de ser um numero inteiro");
                    } catch (IOException e) {
                        System.out.println("Erro: " + e.getMessage());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                case "3" -> {
                    System.out.print("Nome do cliente: ");
                    String alvo = scanner.nextLine().trim();
                    try {
                        String resposta = cliente.novaJanelaCliente(alvo);
                        System.out.println(resposta);
                    } catch (IOException e) {
                        System.out.println("Erro: " + e.getMessage());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                case "4" -> {
                    System.out.print("Nome da instituicao: ");
                    String alvo = scanner.nextLine().trim();
                    try {
                        String resposta = cliente.novaJanelaInstituicao(alvo);
                        System.out.println(resposta);
                    } catch (IOException e) {
                        System.out.println("Erro: " + e.getMessage());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                case "5" -> {
                    try {
                        Mensagens.EstadoSistema estado = cliente.consultarEstadoSistema();
                        System.out.println("--- ESTADO DO SISTEMA ---");
                        System.out.println("Parametros: T=" + estado.custoEtapa()
                            + ", LC=" + estado.limiteCliente()
                            + ", LI=" + estado.limiteInstituicao()
                            + ", etapas em espera por tokens=" + estado.pedidosEmEspera());

                        System.out.println("Agentes:");
                        if (estado.agentes().isEmpty()) {
                            System.out.println("  (nenhum)");
                        } else {
                            for (Mensagens.InfoAgenteMsg a : estado.agentes()) {
                                System.out.println("  [" + a.estado() + "] tipo=" + a.tipo()
                                    + " " + a.host() + ":" + a.porto()
                                    + " | ocupadas=" + a.ocupadas()
                                    + "/" + a.maxConcorrentes()
                                    + " (livres=" + a.livres() + ")");
                            }
                        }

                        System.out.println("Tarefas em curso:");
                        if (estado.tarefas().isEmpty()) {
                            System.out.println("  (nenhuma)");
                        } else {
                            for (Mensagens.InfoTarefaMsg t : estado.tarefas()) {
                                System.out.println("  Pedido #" + t.idPedido()
                                    + " (" + t.cliente() + "@" + t.instituicao() + ")"
                                    + " | estado=" + t.estado()
                                    + " | progresso=" + t.concluidas() + "/" + t.total()
                                    + " | bloqueadas=" + t.bloqueadas());
                            }
                        }

                        System.out.println("Consumo por cliente: " + estado.consumoClientes());
                        System.out.println("Consumo por instituicao: " + estado.consumoInstituicoes());
                    } catch (IOException e) {
                        System.out.println("Erro: " + e.getMessage());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                case "0" -> {
                    System.out.println("Escolheu Terminar Sessão");
                    return;
                }

                default -> {
                    System.out.println("Opção Inválida");

                }

            }
        }

    }

    private static void submeterTarefa(Cliente cliente, Scanner scanner) {
        System.out.print("Ficheiro do grafo (ex: grafos/enunciado.txt): ");
        String caminho = scanner.nextLine().trim();

        Grafo grafo;
        try {
            grafo = LeitorGrafo.ler(caminho);
        } catch (IOException e) {
            System.out.println("Erro ao ler o grafo: " + e.getMessage());
            return;
        }

        System.out.print("Input (strings separadas por virgulas, ex: x ou ola,mundo): ");
        String linha = scanner.nextLine();
        List<String> input = new ArrayList<>();
        for (String s : linha.split(",")) {
            if (!s.trim().isEmpty()) {
                input.add(s.trim());
            }
        }
        if (input.isEmpty()) {
            System.out.println("O input nao pode ser vazio");
            return;
        }

        int numero = ++contadorTarefas;   // só a thread do menu mexe no contador

        // submeter() bloqueia até a tarefa acabar: corre numa thread à parte
        // para o menu continuar a responder e poder haver várias tarefas em simultâneo.
        Thread t = new Thread(() -> {
            try {
                List<String> resultado = cliente.submeter(grafo, input);
                System.out.println("\n[Tarefa #" + numero + "] concluida: " + resultado);
            } catch (IOException e) {
                System.out.println("\n[Tarefa #" + numero + "] erro: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "ui-tarefa-" + numero);
        t.start();

        System.out.println("Tarefa #" + numero + " submetida. O resultado aparece quando estiver pronto.");
    }

}
