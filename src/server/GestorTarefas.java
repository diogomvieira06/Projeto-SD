package server;

import common.Mensagens;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

// Regista tarefas em curso para permitir consultas de estado pelo cliente e pelo admin.
// Usa o seu proprio lock e devolve snapshots imutaveis (InfoTarefaMsg).
public class GestorTarefas {

    private static final class RegistoTarefa {
        final int idPedido;
        final String cliente;
        final String instituicao;
        final int totalEtapas;
        int concluidas = 0;
        int bloqueadas = 0;

        RegistoTarefa(int idPedido, String cliente, String instituicao, int totalEtapas) {
            this.idPedido = idPedido;
            this.cliente = cliente;
            this.instituicao = instituicao;
            this.totalEtapas = totalEtapas;
        }

        Mensagens.InfoTarefaMsg toMsg() {
            String estado = (bloqueadas > 0) ? "BLOQUEADA" : "EM_EXECUCAO";
            return new Mensagens.InfoTarefaMsg(
                idPedido, cliente, instituicao, estado, concluidas, totalEtapas, bloqueadas
            );
        }
    }

    private final ReentrantLock l = new ReentrantLock();
    private final Map<Integer, RegistoTarefa> ativas = new LinkedHashMap<>();
    private int proximoIdTarefa = 1;

    // Regista uma tarefa e atribui-lhe um identificador global.
    public int registar(int idPedido, String cliente,
                       String instituicao, int totalEtapas) {
        l.lock();
        try {
            int idTarefa = proximoIdTarefa++;
        
            ativas.put(idTarefa, new RegistoTarefa(
                idPedido, cliente, instituicao, totalEtapas
            ));
        
            return idTarefa;
        } finally {
            l.unlock();
        }
    }

    public void incrementarConcluida(int idPedido) {
        l.lock();
        try {
            RegistoTarefa r = ativas.get(idPedido);
            if (r != null) {
                r.concluidas++;
            }
        } finally {
            l.unlock();
        }
    }

    public void alterarBloqueadas(int idPedido, int delta) {
        l.lock();
        try {
            RegistoTarefa r = ativas.get(idPedido);
            if (r != null) {
                r.bloqueadas = Math.max(0, r.bloqueadas + delta);
            }
        } finally {
            l.unlock();
        }
    }

    public void remover(int idPedido) {
        l.lock();
        try {
            ativas.remove(idPedido);
        } finally {
            l.unlock();
        }
    }

    public List<Mensagens.InfoTarefaMsg> listarPorCliente(String cliente) {
        l.lock();
        try {
            List<Mensagens.InfoTarefaMsg> resultado = new ArrayList<>();
            for (RegistoTarefa r : ativas.values()) {
                if (r.cliente.equals(cliente)) {
                    resultado.add(r.toMsg());
                }
            }
            return resultado;
        } finally {
            l.unlock();
        }
    }

    public List<Mensagens.InfoTarefaMsg> listarTodas() {
        l.lock();
        try {
            List<Mensagens.InfoTarefaMsg> resultado = new ArrayList<>(ativas.size());
            for (RegistoTarefa r : ativas.values()) {
                resultado.add(r.toMsg());
            }
            return resultado;
        } finally {
            l.unlock();
        }
    }
}
