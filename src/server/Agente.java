package server;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.locks.Condition;

//todos os acessos sao feitos com o lock do GestorAgentes
public class Agente {
    final String tipo;
    final String host;
    final int porto;
    final int maxConcorrentes;
    final Deque<ConexaoAgente> livres = new ArrayDeque<>();//formato da deque: FIFO, ou seja, o agente que ficou livre primeiro é o que vai ser usado primeiro
    final List<ConexaoAgente> paraFechar = new ArrayList<>();//conexoes aguardando fecho pelo remover()
    final Condition semOcupadas;//acorda o admin quando ocupadas chega a 0
    int ocupadas = 0;
    boolean removendo = false;//impede novas etapas de escolher este agente
    boolean falhou = false;//true se saiu por falha a meio de um RPC
    boolean fecharAoDevolver = false;//true quando devolverConexao/reportarFalha deve fechar fora do lock

    Agente(String tipo, String host, int porto, int maxConcorrentes, Condition semOcupadas){
        this.tipo = tipo;
        this.porto = porto;
        this.host = host;
        this.maxConcorrentes = maxConcorrentes;
        this.semOcupadas = semOcupadas;
    }
}
