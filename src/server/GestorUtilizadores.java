package server;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.locks.ReentrantLock;

public class GestorUtilizadores {
    private final Map<String, Utilizador> utilizadores;
    private final GestorInstituicoes gestorInstituicoes;
    private final ReentrantLock l;

    public GestorUtilizadores(GestorInstituicoes gestorInstituicoes) {
        this.utilizadores = new HashMap<>();
        this.gestorInstituicoes = gestorInstituicoes;
        this.l = new ReentrantLock();
    }

    // Ordem de locks: GestorUtilizadores -> GestorInstituicoes
    public boolean registar(String nome, String password, String instituicao) {
        l.lock();
        try {
            if (utilizadores.containsKey(nome)) { // Se o utilizador já existe, retorna false
                return false;
            }
            Utilizador novoUtilizador = new Utilizador(nome, password, instituicao);
            utilizadores.put(nome, novoUtilizador);
            gestorInstituicoes.garantirInstituicao(instituicao);
            return true;
        } finally {
            l.unlock();
        }
    }

    public boolean autenticar(String nome, String password, String instituicao) {
        l.lock();
        try {
            Utilizador u = utilizadores.get(nome);
            return (u != null
                && u.verificarPassword(password)
                && u.getInstituicao().equals(instituicao));
        } finally {
            l.unlock();
        }
    }
}