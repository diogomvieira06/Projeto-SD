package server;

import java.util.ArrayDeque;
import java.util.Deque;

//todos os acessos sao feitos com o lock do GestorAgentes
public class Agente {
    final String tipo;
    final String host;
    final int porto;
    final int maxConcorrentes;
    final Deque<ConexaoAgente> livres = new ArrayDeque<>();//formato da deque: FIFO, ou seja, o agente que ficou livre primeiro é o que vai ser usado primeiro
    int ocupadas = 0;

    Agente(String tipo, String host, int porto, int maxConcorrentes){
        this.tipo = tipo;
        this.porto = porto;
        this.host = host;
        this.maxConcorrentes = maxConcorrentes;
    }
}
