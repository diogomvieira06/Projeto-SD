package ui;

import client.Cliente;
import java.net.Socket;
import java.io.IOException;
import java.util.Scanner;




public class UI {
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
                    System.out.println("Escolheu Submeter Tarefa");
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
                    System.out.println("Escolheu Remover Agente");
                }

                case "3" -> {
                    System.out.println("Escolheu Nova janela de cliente");
                }

                case "4" -> {
                    System.out.println("Escolheu Nova janela de instituicao");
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

}
