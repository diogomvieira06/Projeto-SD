package server;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.locks.ReentrantLock;

public class GestorUtilizadores {
    private final Map<String, Utilizador> utilizadores;
    private final ReentrantLock l;

    public GestorUtilizadores() {
        this.utilizadores = new HashMap<>();
        this.l = new ReentrantLock();
    }

    public boolean registar(String nome, String password, String instituicao) {
        l.lock();
        try {
            if (utilizadores.containsKey(nome)) { // Se o utilizador já existe, retorna false
                return false;

            }
            else {
                Utilizador novoUtilizador = new Utilizador(nome, password, instituicao);
                utilizadores.put(nome, novoUtilizador);
                return true;
            }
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