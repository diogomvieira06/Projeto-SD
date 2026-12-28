package ui;

import client.Cliente;
import common.Frame;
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
        Thread leitorNotificacoes = new Thread(() -> {
            try {
                while (true) {
                    Frame n = cliente.receberNotificacao();
                    String mensagem = Mensagens.desserializarString(n.getDados());
                    String estado = Tipos.nome(n.getTipo());
                    System.out.println("\n[Notificacao pedido #" + n.getId() + "] " + estado + ": " + mensagem);
                }
            } catch (IOException e) {
                // ligação fechada ao terminar sessão
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "ui-notificacoes");
        leitorNotificacoes.setDaemon(true);
        leitorNotificacoes.start();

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
                    System.out.println("Escolheu Consultar Tarefas");
                }

                case "3" -> {
                    System.out.println("Escolheu Tokens");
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
                    System.out.println("Escolheu Consultar estado do sistema");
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
