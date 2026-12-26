package common;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Grafo {
    private final List<Etapa> etapas;
    public Grafo(List<Etapa> etapas) {
        this.etapas = List.copyOf(etapas);
    }
    public List<Etapa> getEtapas() {
        return etapas;
    }
    public Set<String> getTipos() {
        Set<String> tipos = new HashSet<>();
        for (Etapa e : etapas) {
            tipos.add(e.getTipo());
        }
        return tipos;
    }

    public void serializar(DataOutputStream out) throws IOException {
        out.writeInt(etapas.size());
        for (Etapa e : etapas) {
            out.writeInt(e.getId());
            out.writeUTF(e.getTipo());
            List<Integer> deps = e.getDependencias();
            out.writeInt(deps.size());
            for (int depId : deps) {
                out.writeInt(depId);
            }
        }
    }
    
    public static Grafo desserializar(DataInputStream in) throws IOException {
        int nEtapas = in.readInt();
        if (nEtapas < 0) {
            throw new IOException("Numero de etapas negativo: " + nEtapas);
        }
        List<Etapa> etapas = new ArrayList<>(nEtapas);
        for (int i = 0; i < nEtapas; i++) {
            int id = in.readInt();
            String tipo = in.readUTF();
            int nDeps = in.readInt();
            if (nDeps < 0) {
                throw new IOException("Numero de dependencias negativo: " + nDeps);
            }
            List<Integer> deps = new ArrayList<>(nDeps);
            for (int j = 0; j < nDeps; j++) {
                deps.add(in.readInt());
            }
            etapas.add(new Etapa(id, tipo, deps));
        }
        return new Grafo(etapas);
    }

    public void validar() {
        if (etapas.isEmpty()) {
            throw new IllegalArgumentException("O grafo nao pode ser vazio");
        }
        Map<Integer, Etapa> porId = new HashMap<>();
        Map<Integer, Integer> grauEntrada = new HashMap<>();
        Map<Integer, List<Integer>> dependentes = new HashMap<>();
        // 1. IDs unicos e tipos validos
        for (Etapa e : etapas) {
            if (e.getTipo() == null || e.getTipo().isBlank()) {
                throw new IllegalArgumentException("Etapa " + e.getId() + " com tipo invalido");
            }
            if (porId.put(e.getId(), e) != null) {
                throw new IllegalArgumentException("ID de etapa duplicado: " + e.getId());
            }
            grauEntrada.put(e.getId(), 0);
            dependentes.put(e.getId(), new ArrayList<>());
        }

        // 2. Dependencias validas (existem, sem self-loop e sem duplicados)
        for (Etapa e : etapas) {
            Set<Integer> vistas = new HashSet<>();
            for (int depId : e.getDependencias()) {
                if (!porId.containsKey(depId)) {
                    throw new IllegalArgumentException(
                            "Etapa " + e.getId() + " depende de etapa inexistente: " + depId);
                }
                if (depId == e.getId()) {
                    throw new IllegalArgumentException(
                            "Etapa " + e.getId() + " depende de si propria (ciclo)");
                }
                if (!vistas.add(depId)) {
                    throw new IllegalArgumentException(
                            "Dependencia duplicada na etapa " + e.getId() + ": " + depId);
                }
                dependentes.get(depId).add(e.getId());
                grauEntrada.put(e.getId(), grauEntrada.get(e.getId()) + 1);
            }
        }

        // 3. Exatamente uma entrada (grauEntrada == 0) e uma saida (sem dependentes)
        int entradas = 0;
        int saidas = 0;
        Deque<Integer> fila = new ArrayDeque<>();
        for (Etapa e : etapas) {
            int id = e.getId();
            if (grauEntrada.get(id) == 0) {
                entradas++;
                fila.addLast(id);
            }
            if (dependentes.get(id).isEmpty()) {
                saidas++;
            }
        }
        if (entradas != 1) {
            throw new IllegalArgumentException(
                    "O grafo deve ter exatamente uma etapa de entrada (encontradas: " + entradas + ")");
        }
        if (saidas != 1) {
            throw new IllegalArgumentException(
                    "O grafo deve ter exatamente uma etapa de saida (encontradas: " + saidas + ")");
        }

         // 4. Detecao de ciclos (ordenacao topologica - Kahn)
        int visitadas = 0;
        while (!fila.isEmpty()) {
            int atual = fila.removeFirst();
            visitadas++;
            for (int dep : dependentes.get(atual)) {
                int novoGrau = grauEntrada.get(dep) - 1;
                grauEntrada.put(dep, novoGrau);
                if (novoGrau == 0) {
                    fila.addLast(dep);
                }
            }
        }
        if (visitadas != etapas.size()) {
            throw new IllegalArgumentException("O grafo contem ciclos");
        }
    }
}