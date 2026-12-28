package server;

import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.locks.ReentrantLock;

public class GestorInstituicoes {

    private final Map<String, Integer> instituicoes;// String é o nome, o int é o numero utilizado de tokens
    private final int limiteInstituicao;
    private final ReentrantLock l;

    public GestorInstituicoes(int limiteInstituicao) {
        this.instituicoes = new HashMap<>();
        this.limiteInstituicao = limiteInstituicao;
        this.l = new ReentrantLock();
    }

    // Cria uma instituição, caso ainda não exista,
    // inicializando o consumo de tokens a zero.
    public void garantirInstituicao(String nome) {
        l.lock();
        try {
            instituicoes.putIfAbsent(nome, 0);
        } finally {
            l.unlock();
        }
    }

    public boolean existe(String nome) {
        l.lock();
        try {
            return instituicoes.containsKey(nome);
        } finally {
            l.unlock();
        }
    }
}