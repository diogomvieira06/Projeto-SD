package server;

import common.Mensagens;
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
    private final List<Agente> agentesEmRemocao = new ArrayList<>();//visiveis em ESTADO_SISTEMA enquanto terminam RPCs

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
            if(procurarAgente(host, porto) != null){//verifica se ja existe um agente com o mesmo host e porto
                fecharTodas(conexoes);
                throw new IOException("Agente " + host + ":" + porto + " ja registado");
            }
            //cria o agente e associa as conexoes
            //o dono da conexao e o proprio agente, para quando a etapa devolver a conexao, sabermos a quem pertence
            Agente agente = new Agente(tipo, host, porto, n, l.newCondition());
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

    //chamado com o lock adquirido
    private boolean temAgentesInterno(String tipo){
        List<Agente> doTipo = agentesPorTipo.get(tipo);
        return doTipo != null && !doTipo.isEmpty();
    }

    //usado ao validar um SUBMETER
    public boolean temAgentes(String tipo){
        l.lock();
        try{
            return temAgentesInterno(tipo);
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
            if(!a.removendo && !a.livres.isEmpty() && (melhor == null || a.livres.size() > melhor.livres.size())){
                melhor = a;
            }
        }
        return melhor;
    }

    //da uma conexao livre de um agente deste tipo
    //bloqueia enquanto todas as conexoes deste tipo tiverem ocupadas
    //lanca IOException se nao existirem agentes disponiveis deste tipo
    public ConexaoAgente obterConexao(String tipo) throws IOException, InterruptedException{
        l.lock();
        try{
            Condition cond = condicaoDoTipo(tipo);
            Agente agente;
            while((agente = escolherAgente(tipo)) == null){
                if(!temAgentesInterno(tipo)){
                    throw new IOException("Nao existem agentes disponiveis do tipo " + tipo);
                }
                cond.await();
            }

            agente.ocupadas++;//nr de conexoes do agente incrementa
            return agente.livres.removeFirst();
        } finally {
            l.unlock();
        }
    }

    //a etapa devolve a conexao quando termina o RPC com sucesso
    public void devolverConexao(ConexaoAgente conexao){
        ConexaoAgente paraFecharForaLock = null;
        l.lock();
        try{
            Agente agente = donoDaConexao.get(conexao);
            if(agente == null) return;

            agente.ocupadas--;
            if(agente.removendo){
                donoDaConexao.remove(conexao);
                if(agente.fecharAoDevolver){
                    paraFecharForaLock = conexao;
                } else {
                    agente.paraFechar.add(conexao);
                }
                if(agente.ocupadas == 0){
                    agente.semOcupadas.signalAll();
                }
            } else {
                agente.livres.addLast(conexao);
                //libertou se 1 conexao deste tipo, ent acordamos 1 etapa q esta a espera deste tipo
                condicaoDoTipo(agente.tipo).signal();
            }
        } finally{
            l.unlock();
        }

        if(paraFecharForaLock != null){
            fecharSilenciosamente(paraFecharForaLock);
        }
    }

    //chamado quando um RPC falha com IOException:
    //remove o agente se ainda estiver ativo, fecha as conexoes livres fora do lock e evita reutilizar o socket partido
    public void reportarFalha(ConexaoAgente conexao){
        List<ConexaoAgente> aFechar = new ArrayList<>();
        l.lock();
        try{
            Agente agente = donoDaConexao.remove(conexao);
            if(agente == null) return;

            agente.ocupadas--;
            if(!agente.removendo){
                agente.removendo = true;
                agente.falhou = true;
                agente.fecharAoDevolver = true;
                removerDaListaDoTipo(agente);
                drenarLivres(agente, aFechar);
                aFechar.add(conexao);
            } else {
                if(agente.fecharAoDevolver){
                    aFechar.add(conexao);
                } else {
                    agente.paraFechar.add(conexao);
                }
                if(agente.ocupadas == 0){
                    agente.semOcupadas.signalAll();
                }
            }
        } finally{
            l.unlock();
        }

        fecharTodas(aFechar);
    }

    //admin remove um agente: impede novas etapas, espera pelos RPCs em curso, fecha todas as conexoes fora do lock e so depois retorna
    public int remover(String host, int porto) throws IOException, InterruptedException{
        List<ConexaoAgente> aFechar = new ArrayList<>();
        boolean interrompido = false;
        Agente alvo;

        l.lock();
        try{
            alvo = procurarAgente(host, porto);
            if(alvo == null){
                throw new IOException("Agente " + host + ":" + porto + " nao encontrado");
            }

            alvo.removendo = true;
            removerDaListaDoTipo(alvo);
            agentesEmRemocao.add(alvo);
            while(!alvo.livres.isEmpty()){
                ConexaoAgente c = alvo.livres.removeFirst();
                donoDaConexao.remove(c);
                alvo.paraFechar.add(c);
            }

            try{
                while(alvo.ocupadas > 0){
                    alvo.semOcupadas.await();
                }
            } catch(InterruptedException e){
                alvo.fecharAoDevolver = true;
                interrompido = true;
            }

            agentesEmRemocao.remove(alvo);
            aFechar.addAll(alvo.paraFechar);
            alvo.paraFechar.clear();
        } finally{
            l.unlock();
        }

        //so fecha os sockets fora do lock e confirma depois de fechar todos
        fecharTodas(aFechar);
        if(interrompido){
            throw new InterruptedException("Espera pela remocao do agente interrompida");
        }
        return aFechar.size();
    }

    public List<Mensagens.InfoAgenteMsg> listarAgentes(){
        l.lock();
        try{
            List<Mensagens.InfoAgenteMsg> resultado = new ArrayList<>();
            for(List<Agente> lista : agentesPorTipo.values()){
                for(Agente a : lista){
                    resultado.add(new Mensagens.InfoAgenteMsg(
                        a.tipo, a.host, a.porto, a.maxConcorrentes,
                        a.ocupadas, a.livres.size(), "ATIVO"
                    ));
                }
            }
            for(Agente a : agentesEmRemocao){
                resultado.add(new Mensagens.InfoAgenteMsg(
                    a.tipo, a.host, a.porto, a.maxConcorrentes,
                    a.ocupadas, a.livres.size(), a.falhou ? "FALHOU" : "A_REMOVER"
                ));
            }
            return resultado;
        } finally{
            l.unlock();
        }
    }

    //chamado com o lock adquirido
    private Agente procurarAgente(String host, int porto){
        for(List<Agente> lista : agentesPorTipo.values()){
            for(Agente a : lista){
                if(a.host.equals(host) && a.porto == porto){
                    return a;
                }
            }
        }
        return null;
    }

    //chamado com o lock adquirido
    private void removerDaListaDoTipo(Agente agente){
        List<Agente> doTipo = agentesPorTipo.get(agente.tipo);
        if(doTipo != null){
            doTipo.remove(agente);
            if(doTipo.isEmpty()){
                //sem agentes deste tipo: acorda etapas bloqueadas para falharem em vez de ficarem presas
                condicaoDoTipo(agente.tipo).signalAll();
            }
        }
    }

    //chamado com o lock adquirido
    private void drenarLivres(Agente agente, List<ConexaoAgente> destino){
        while(!agente.livres.isEmpty()){
            ConexaoAgente c = agente.livres.removeFirst();
            donoDaConexao.remove(c);
            destino.add(c);
        }
    }

    private static void fecharTodas(List<ConexaoAgente> conexoes) {
        for (ConexaoAgente c : conexoes) {
            fecharSilenciosamente(c);
        }
    }

    private static void fecharSilenciosamente(ConexaoAgente c) {
        try { c.close(); } catch (IOException ignored) {}
    }
}
