package server;

public class Utilizador {
    private final String nome;
    private final String password;
    private final String instituicao;

    public Utilizador(String nome, String password, String instituicao) {
        this.nome = nome;
        this.password = password;
        this.instituicao = instituicao;
    }

    public String getNome() {
        return nome;
    }


    public String getInstituicao() {
        return instituicao;
    }

    public boolean verificarPassword(String password) {
        return this.password.equals(password);
    } 

}