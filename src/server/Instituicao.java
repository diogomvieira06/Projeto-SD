package server;

public class Instituicao {
    private final String nome;
    private final int limiteTokens;

    public Instituicao(String nome, int limiteTokens) {
        this.nome = nome;
        this.limiteTokens = limiteTokens;
    }

    public String getNome() {
        return nome;
    }

    public int getLimiteTokens() {
        return limiteTokens;
    }
}
