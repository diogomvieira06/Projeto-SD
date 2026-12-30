package server;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class GestorTokens {

    //Representa um pedido de espera de um cliente
    // Cada pedido tem uma condição associada para que o cliente possa esperar até que seja acordado
    private static class PedidoEspera {
        final String cliente;
        final String instituicao;
        final Condition cond;
        boolean concedido = false;

        PedidoEspera(String cliente, String instituicao, Condition cond) {
            this.cliente = cliente;
            this.instituicao = instituicao;
            this.cond = cond;
        }
    }

    private final int custoEtapa;        // T
    private final int limiteCliente;     // LC
    private final int limiteInstituicao; // LI

    private final ReentrantLock l = new ReentrantLock();
    private final Map<String, Integer> consumoCliente = new HashMap<>();
    private final Map<String, Integer> consumoInstituicao = new HashMap<>();
    private final List<PedidoEspera> espera = new LinkedList<>();

    public GestorTokens(int custoEtapa, int limiteCliente, int limiteInstituicao) {
        if (custoEtapa <= 0) {
            throw new IllegalArgumentException("T tem de ser positivo");
        }
        if (limiteCliente < custoEtapa || limiteInstituicao < custoEtapa) {
            throw new IllegalArgumentException("LC e LI tem de ser >= T");
        }
        this.custoEtapa = custoEtapa;
        this.limiteCliente = limiteCliente;
        this.limiteInstituicao = limiteInstituicao;
    }

    // Chamado sempre com l fechado


    // Verifica se é possível consumir T sem ultrapassar os limites de cliente e instituição
    private boolean podeConsumir(String cliente, String instituicao) {
        int usadoC = consumoCliente.getOrDefault(cliente, 0);
        int usadoI = consumoInstituicao.getOrDefault(instituicao, 0);
        return usadoC + custoEtapa <= limiteCliente
            && usadoI + custoEtapa <= limiteInstituicao;
    }

    private void consumir(String cliente, String instituicao) {
        consumoCliente.put(cliente, consumoCliente.getOrDefault(cliente, 0) + custoEtapa);
        consumoInstituicao.put(instituicao, consumoInstituicao.getOrDefault(instituicao, 0) + custoEtapa);
    }

    // Tenta consumir T sem bloquear (permite decidir se notifica bloqueio fora do lock)
    public boolean tentarAdquirir(String cliente, String instituicao) {
        l.lock();
        try {
            if (!podeConsumir(cliente, instituicao)) {
                return false;
            }
            consumir(cliente, instituicao);
            return true;
        } finally {
            l.unlock();
        }
    }

    // Bloqueia até iniciar uma janela que permita consumir ambos os limites

    public void adquirir(String cliente, String instituicao) throws InterruptedException {
        l.lock();
        try {
            if (podeConsumir(cliente, instituicao)) {
                consumir(cliente, instituicao);
                return;
            }

            //nao ha tokens disponiveis, adiciona o pedido à lista de espera e aguarda até que seja acordado
            PedidoEspera pedido = new PedidoEspera(cliente, instituicao, l.newCondition());
            espera.add(pedido);

            //concedido significa que o pedido foi acordado e os tokens já foram descontados, então não é necessário remover da lista de espera
            try {
                while (!pedido.concedido) {
                    pedido.cond.await();
                }
            } catch (InterruptedException e) {
                if (!pedido.concedido) {
                    espera.remove(pedido);
                    throw e;
                }
                // Os tokens já foram descontados para este pedido; preserva a interrupção.
                Thread.currentThread().interrupt();
            }
        } finally {
            l.unlock();
        }
    }

    //poe o consumo a 0 e percorre a lista de espera por ordem de chegada, acordando apenas quem cabe em ambos os limites
    public int novaJanelaCliente(String cliente) {
        l.lock();
        try {
            consumoCliente.put(cliente, 0);
            return acordarElegiveis(cliente, null);//so olha para etapas deste cliente
        } finally {
            l.unlock();
        }
    }

    public int novaJanelaInstituicao(String instituicao) {
        l.lock();
        try {
            consumoInstituicao.put(instituicao, 0);
            return acordarElegiveis(null, instituicao);//olha para etapas de qualquer cliente desta instituicao
        } finally {
            l.unlock();
        }
    }


    // Percorre por ordem de chegada e acorda apenas em quem cabe em ambos os limites
    private int acordarElegiveis(String cliente, String instituicao) {
        int acordados = 0;
        Iterator<PedidoEspera> it = espera.iterator();
        while (it.hasNext()) {
            PedidoEspera p = it.next();
            boolean alvo = (cliente == null || p.cliente.equals(cliente))
                        && (instituicao == null || p.instituicao.equals(instituicao));

            if (alvo && podeConsumir(p.cliente, p.instituicao)) {
                consumir(p.cliente, p.instituicao);
                p.concedido = true;
                it.remove();
                p.cond.signal();
                acordados++;
            }
        }
        return acordados;
    }

    //record é uma forma curta de declarar um class q só serve para guardar dados
    //é mais rapido fazer assim, porque não é necessário criar getters, setters, equals, hashcode, toString, etc
    public record ConsumoCliente(int custoEtapa, int usadoCliente, int limiteCliente,
                                 int usadoInstituicao, int limiteInstituicao) {}

    public record SnapshotTokens(int custoEtapa, int limiteCliente, int limiteInstituicao,
                                 int pedidosEmEspera,
                                 Map<String, Integer> consumoClientes,
                                 Map<String, Integer> consumoInstituicoes) {}

    public ConsumoCliente consultarConsumo(String cliente, String instituicao) {
        l.lock();
        try {
            return new ConsumoCliente(
                custoEtapa,
                consumoCliente.getOrDefault(cliente, 0),
                limiteCliente,
                consumoInstituicao.getOrDefault(instituicao, 0),
                limiteInstituicao
            );
        } finally {
            l.unlock();
        }
    }

    // copia atual do estado do gestor de tokens
    public SnapshotTokens snapshot() {
        l.lock();
        try {
            return new SnapshotTokens(
                custoEtapa,
                limiteCliente,
                limiteInstituicao,
                espera.size(),
                Map.copyOf(consumoCliente),
                Map.copyOf(consumoInstituicao)
            );
        } finally {
            l.unlock();
        }
    }
}