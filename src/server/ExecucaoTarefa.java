package server;

import common.Etapa;
import common.Frame;
import common.Grafo;
import common.Mensagens;
import common.Tipos;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/*
RESUMO DO QUE ACONTECE QUANDO EXECUTAMOS UMA TAREFA (GRAFO) SUBMETIDA POR UM CLIENTE:
 - O cliente envia um pedido de submissão de grafo com inputs
 - O servidor cria uma ExecucaoTarefa para gerir a execução do grafo
 - A ExecucaoTarefa cria uma thread para cada etapa do grafo, mas só lança a thread de uma etapa quando todas as suas dependências estiverem concluídas
 - Cada thread de etapa obtém uma conexão com um agente do tipo necessário, envia os inputs para o agente e recebe os outputs
 - Quando uma etapa termina, a ExecucaoTarefa verifica se há etapas dependentes prontas para serem lançadas e lança as threads correspondentes
 - Quando a etapa de saída do grafo termina, a ExecucaoTarefa envia o resultado final para o cliente
 - Se alguma etapa falhar, a ExecucaoTarefa envia uma mensagem de erro para o cliente e termina a execução do grafo
*/


//executa uma tarefa (grafo) submetida por um cliente
//so se cria a thread de uma etapa quando ela fica pronta
//a etapa que acaba é lancada as seguintes. Nenhuma thread fica a espera de dependencias
public class ExecucaoTarefa {
    private final List<String> inputCliente;//input de entrada
    private final SessaoCliente sessao;
    private final int idPedido;//temos de levar o meso idPedido para o despacher do cliente e entregar a thread que chamou submeter
    private int idTarefa;
    private final GestorAgentes gestorAgentes;//para obter e devolver conexoes
    private final GestorTokens gestorTokens;
    private final GestorTarefas gestorTarefas;
    private final String cliente;
    private final String instituicao;


    //estrutura do grafo, calculada no inicio e dps nunca mais é alterada
    private final Map<Integer, Etapa> porId = new HashMap<>();// grafo id->etapa
    private final Map<Integer, List<Integer>> dependentes = new HashMap<>();
    private final int idEntrada;
    private final int idSaida;

    // Estado partilhado entre as threads das etapas: protegido por l
    private final ReentrantLock l = new ReentrantLock();
    private final Map<Integer, Integer> pendentes = new HashMap<>();   // deps por acabar
    private final Map<Integer, List<String>> outputs = new HashMap<>();
    private boolean terminada = false;   // garante uma só resposta ao cliente
    private int etapasBloqueadas = 0;


    public ExecucaoTarefa(Grafo grafo, List<String> inputCliente, SessaoCliente sessao,
                          int idPedido, GestorAgentes gestorAgentes, GestorTokens gestorTokens,
                          GestorTarefas gestorTarefas, String cliente, String instituicao){
        this.inputCliente = List.copyOf(inputCliente);
        this.sessao = sessao;
        this.idPedido = idPedido;
        this.gestorAgentes = gestorAgentes;
        this.gestorTokens = gestorTokens;
        this.gestorTarefas = gestorTarefas;
        this.cliente = cliente;
        this.instituicao = instituicao;
        
        /*
        1º passagem preenche o porId, cria uma lista vazia em dependentes para cada etapa e poe em pendentes o nr de dependencias de cada uma
            exemplo do enunciado: {1->0, 2->1, 3->1, 4->2}
        */
        for(Etapa e : grafo.getEtapas()){
            porId.put(e.getId(), e);
            dependentes.put(e.getId(), new ArrayList<>());
            pendentes.put(e.getId(), e.getDependencias().size());
        }

        /*
        2º passagem: a etapa sem dependencias é a entrada
        para cada dependencia dep de uma etapa e, acrescenta e á lista de dependentes
        */
        int entrada = -1;
        for(Etapa e : grafo.getEtapas()){
            if(e.getDependencias().isEmpty()) entrada = e.getId();
            for(int dep : e.getDependencias()){
                dependentes.get(dep).add(e.getId());
            }
        }

        /*
        3 passagem: a etapa cuja lista de dependentes ficou vazia é a saida
        */
        int saida = -1;
        for(Etapa e : grafo.getEtapas()){
            if (dependentes.get(e.getId()).isEmpty()) saida = e.getId();
        }
        this.idEntrada = entrada;
        this.idSaida = saida;
    }



    // Regista a tarefa e inicia a execução da primeira etapa.
    public void iniciar() {
        this.idTarefa = gestorTarefas.registar(
            idPedido, cliente, instituicao, porId.size()
        );

        lancar(porId.get(idEntrada), inputCliente);
    }

    //lanca a thread leitora da etapa, que vai executar a etapa e depois chamar concluirEtapa
    private void lancar(Etapa etapa, List<String> input){
        Thread t = new Thread(() -> executarEtapa(etapa, input), "tarefa-" + idPedido + "-etapa-" + etapa.getId());
        t.start();
    }


    /*
    1. adquire T tokens do cliente e da instituicao (bloqueia e notifica se exceder um limite)
    2. pede conexao ao gestor de agentes (tokens primeiro, conexao depois)
    3. faz o RPC -> envia input e recebe output
    4. se o agente falhar a meio do RPC, reporta a falha e tenta outro agente do mesmo tipo
    5. devolve a conexao ao gestor quando o RPC termina com sucesso
    6. se nao houver agentes ou houver interrupcao, envia erro ao cliente e termina a tarefa
    */
    private void executarEtapa(Etapa etapa, List<String> input) {
        List<String> output;
        String ultimaCausaRpc = null;
        try {
            if (estaTerminada()) return;

            if (!gestorTokens.tentarAdquirir(cliente, instituicao)) {
                if (!marcarBloqueada()) return; // tarefa ja terminou entretanto
                boolean adquiriu = false;
                try {
                    gestorTokens.adquirir(cliente, instituicao);
                    adquiriu = true;
                } finally {
                    if (adquiriu) {
                        marcarRetomada();
                    } else {
                        decrementarBloqueadaSemNotificar();
                    }
                }
                if (estaTerminada()) return;
            }

            while (true) {
                if (estaTerminada()) return;
                ConexaoAgente conexao = gestorAgentes.obterConexao(etapa.getTipo()); // pode esperar
                boolean falhouRpc = false;
                try {
                    output = conexao.executar(input); // RPC, SEM locks
                    break;
                } catch (IOException e) {
                    falhouRpc = true;
                    ultimaCausaRpc = (e.getMessage() != null) ? e.getMessage() : "ligacao ao agente perdida";
                    gestorAgentes.reportarFalha(conexao);
                    System.err.println("Agente falhou na etapa " + etapa.getId()
                            + " (" + etapa.getTipo() + "): " + ultimaCausaRpc
                            + ". A tentar outro agente...");
                } finally {
                    if (!falhouRpc) {
                        gestorAgentes.devolverConexao(conexao);
                    }
                }
            }
        } catch (IOException e) {
            String causa = (e.getMessage() != null) ? e.getMessage() : "ligacao ao agente perdida";
            if (ultimaCausaRpc != null) {
                causa = "agente falhou (" + ultimaCausaRpc + ") e " + causa;
            }
            falhar("Falha na etapa " + etapa.getId() + " (" + etapa.getTipo() + "): " + causa);
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            falhar("Execucao da etapa " + etapa.getId() + " interrompida");
            return;
        }
        concluirEtapa(etapa, output);
    }

    private boolean estaTerminada() {
        l.lock();
        try {
            return terminada;
        } finally {
            l.unlock();
        }
    }

    private boolean marcarBloqueada() {
        boolean notificar = false;
        l.lock();
        try {
            if (terminada) return false;
            etapasBloqueadas++;
            notificar = (etapasBloqueadas == 1);
        } finally {
            l.unlock();
        }

        if (notificar) {
            notificar(Tipos.BLOQUEADA, "Tarefa bloqueada por limite de tokens");
        }
        gestorTarefas.alterarBloqueadas(idTarefa, 1);
        return true;
    }

    private void marcarRetomada() {
        boolean notificar = false;
        l.lock();
        try {
            if (etapasBloqueadas > 0) {
                etapasBloqueadas--;
            }
            if (!terminada && etapasBloqueadas == 0) {
                notificar = true;
            }
        } finally {
            l.unlock();
        }

        gestorTarefas.alterarBloqueadas(idTarefa, -1);
        if (notificar) {
            notificar(Tipos.RETOMADA, "Tarefa retomada");
        }
    }

    private void decrementarBloqueadaSemNotificar() {
        l.lock();
        try {
            if (etapasBloqueadas > 0) {
                etapasBloqueadas--;
            }
        } finally {
            l.unlock();
        }
        gestorTarefas.alterarBloqueadas(idTarefa, -1);
    }

    private void notificar(int tipo, String mensagem) {
        try {
            enviar(new Frame(idPedido, tipo, Mensagens.serializarString(mensagem)));
        } catch (IOException e) {
            // serialização em memória: não acontece na prática
        }
    }


    /*
    se a tarefa ja terminou, nao faz nada. o output dessa tarefa ja nao interessa, se nao guarda o output    
    */
    private void concluirEtapa(Etapa etapa, List<String> output) {
        List<Etapa> prontas = new ArrayList<>();
        List<List<String>> inputsProntas = new ArrayList<>();
        boolean acabou = false;

        l.lock();
        try {
            if (terminada) return; // outra etapa falhou entretanto
            outputs.put(etapa.getId(), output);

            if (etapa.getId() == idSaida) {
                terminada = true;// a tarefa terminou, envia resultado ao cliente (etapa de saida)
                acabou = true;// fora do lock: enviar resultado ao cliente
            } else {
                //cc, decrementa o contador de dependencias pendentes das etapas dependentes e lança as que ficaram prontas
                //SE N FOSSE O LOCK (ex enunciado) B E C PODIAM MEXER NO CONTADOR EM QUASE NO MESMO INSTANTE E PODIAM ENVIAR A RESPOSTA ERRADA AO CLIENTE
                for (int d : dependentes.get(etapa.getId())) {
                    int falta = pendentes.get(d) - 1;  // "decrementar e testar" com o lock:
                    pendentes.put(d, falta);// só UMA thread vê o 0
                    if (falta == 0) {
                        Etapa seguinte = porId.get(d);
                        prontas.add(seguinte);
                        inputsProntas.add(montarInput(seguinte));
                    }
                }
            }
        } finally {
            l.unlock();
        }

        // Fora do lock: atualizar registo, enviar o resultado ou lançar as etapas prontas
        if (acabou) {
            gestorTarefas.remover(idTarefa);
            try {
                enviar(new Frame(idPedido, Tipos.RESULTADO, Mensagens.serializarResultado(output)));
            } catch (IOException e) {
                // serialização em memória: não acontece na prática
            }
        } else {
            gestorTarefas.incrementarConcluida(idTarefa);
            for (int i = 0; i < prontas.size(); i++) {
                lancar(prontas.get(i), inputsProntas.get(i));
            }
        }
    }


    //junta os outputs de todas as dependencias pela ordem que aparecem na lista
    private List<String> montarInput(Etapa etapa) {
        List<String> input = new ArrayList<>();
        for (int dep : etapa.getDependencias()) {
            input.addAll(outputs.get(dep));
        }
        return input;
    }

    private void falhar(String mensagem) {
        l.lock();
        try {
            if (terminada) return;          // já foi enviada uma resposta
            terminada = true;
        } finally {
            l.unlock();
        }
        gestorTarefas.remover(idTarefa);
        try {
            enviar(new Frame(idPedido, Tipos.ERRO, Mensagens.serializarString(mensagem)));
        } catch (IOException e) {
            // serialização em memória: não acontece na prática
        }
    }

    private void enviar(Frame frame) {
        try {
            sessao.enviar(frame);
        } catch (IOException e) {
            System.err.println("Resposta da tarefa " + idPedido + " descartada: " + e.getMessage());
        }
    }
}