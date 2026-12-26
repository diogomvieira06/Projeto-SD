package client;

import common.Frame;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;


public class PedidoPendente {
    private Frame resposta;
    private final Condition condicao;

    public PedidoPendente(ReentrantLock lock) {
        this.resposta = null;
        this.condicao = lock.newCondition();
    }

    public Frame getResposta() {
        return resposta;
    }

    public Condition getCondicao() {
        return condicao;
    }

    public void setResposta(Frame resposta) {
        this.resposta = resposta;
    }
}