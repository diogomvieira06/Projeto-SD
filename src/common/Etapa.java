package common;
import java.util.List;

public class Etapa {
    private final int id;
    private final String tipo;
    private final List<Integer> dependencias;
    public Etapa(int id, String tipo, List<Integer> dependencias) {
        this.id = id;
        this.tipo = tipo;
        this.dependencias = List.copyOf(dependencias);
    }

    public int getId() {
        return id;
    }

    public String getTipo() {
        return tipo;
    }

    public List<Integer> getDependencias() {
        return dependencias;
    }
    
    @Override
    public String toString() {
        return "Etapa[id=" + id + ", tipo=" + tipo + ", deps=" + dependencias + "]";
    }
}