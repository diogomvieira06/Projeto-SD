package server;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;


//sabe que agentes existem e empresta as suas conexoes as etapas
//cada conexao e emprestada a uma unica etapa de cada vez (lock)
public class GestorAgentes {
    private final ReentrantLock l = new ReentrantLock();
    private final Map<String, List<Agente>> agentesPorTipo = new HashMap<>();
    private final Map<String, Condition> livrePorTipo = new HashMap<>();//1 condition por tipo
    private final Map<ConexaoAgente, Agente> donoDaConexao = new HashMap<>();

    //chamado o lock adquirido
    private Condition condicaoDoTipo(String tipo){
        return livrePorTipo.computeIfAbsent(tipo, t -> l.newCondition());//computeIfAbsent -> se nao existir, cria e associa a condicao ao tipo(condition)
    }

    //admin regista um agente, abre N conexoes e guarda-as
    public void registar(String tipo, String host, int porto, int n) throws IOException{
        if(n <= 0) throw new IllegalArgumentException("N tem que ser positivo");

        //abrir conexoes fora do lock
        List<ConexaoAgente> conexoes = new ArrayList<>();
        try{
            for(int i = 0; i < n; i++){
                conexoes.add(new ConexaoAgente(host, porto));
            }
        } catch(IOException e){
            fecharTodas(conexoes);
            throw new IOException("Nao foi possivel ligar ao agente " + host + ":" + porto, e);
        }

        //juntar ao estado partilhado
        l.lock();
        try{
            for(List<Agente> lista: agentesPorTipo.values()){
                for(Agente a : lista){
                    if(a.host.equals(host) && a.porto == porto){//verifica se ja existe um agente com o mesmo host e porto
                        fecharTodas(conexoes);
                        throw new IOException("Agente " + host + ":" + porto + "ja registado");
                    }
                }
            }
            //cria o agente e associa as conexoes
            //o dono da conexao e o proprio agente, para quando a etapa devolver a conexao, sabermos a quem pertence
            Agente agente = new Agente(tipo, host, porto, n);
            List<Agente> doTipo = agentesPorTipo.computeIfAbsent(tipo, t -> new ArrayList<>());
            for(ConexaoAgente c : conexoes){
                agente.livres.addLast(c);
                donoDaConexao.put(c, agente);
            }
            doTipo.add(agente);

            //ficaram N conexoes livres, entao temos que acordas ate N etapas á espera deste tipo
            Condition cond = condicaoDoTipo(tipo);
            for(int i = 0; i < n; i++){
                cond.signal();
            }

        } finally {
            l.unlock();
        }
    }

    //usado ao validar um SUBMETER
    public boolean temAgentes(String tipo){
        l.lock();
        try{
            List<Agente> doTipo = agentesPorTipo.get(tipo);
            return doTipo != null && !doTipo.isEmpty();
        } finally{
            l.unlock();
        }
    }

    //chamado com o lock adquirido, escolhe o agente com mais conexoes livres
    private Agente escolherAgente(String tipo){
        List<Agente> doTipo = agentesPorTipo.get(tipo);
        if(doTipo == null) return null;

        Agente melhor = null;
        for(Agente a : doTipo){
            if(!a.livres.isEmpty() && (melhor == null || a.livres.size() > melhor.livres.size())){
                melhor = a;
            }
        }
        return melhor;
    }

    //da uma conexao livre de um agente deste tipo
    //bloqueia enquanto todas as conexoes deste tipo tiverem ocupadas
    public ConexaoAgente obterConexao(String tipo) throws InterruptedException{
        l.lock();
        try{
            Condition cond = condicaoDoTipo(tipo);
            Agente agente;
            while((agente = escolherAgente(tipo)) == null){
                cond.await();
            }

            agente.ocupadas++;//nr de conexoes do agente incrementa
            return agente.livres.removeFirst();
        } finally {
            l.unlock();
        }
    }

    //a etapa devolve a conexao quando termina o RPC
    public void devolverConexao(ConexaoAgente conexao){
        l.lock();
        try{
            Agente agente = donoDaConexao.get(conexao);
            agente.ocupadas--;
            agente.livres.addLast(conexao);

            //libertou se 1 conexao deste tipo, ent acordamos 1 etapa q esta a espera deste tipo
            condicaoDoTipo(agente.tipo).signal();
        } finally{
            l.unlock();
        }
    }

    private static void fecharTodas(List<ConexaoAgente> conexoes) {
        for (ConexaoAgente c : conexoes) {
            try { c.close(); } catch (IOException ignored) {}
        }
    }
}
