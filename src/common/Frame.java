package common;

public class Frame {
    private final int id;
    private final int tipo;
    private final byte[] dados;

    public Frame(int id, int tipo, byte[] dados){
        this.id = id;
        this.tipo = tipo;
        this.dados = dados;
    }

    public int getId() {return id;}

    public int getTipo(){return tipo;}

    public byte[] getDados() {return dados;}

    @Override
    public String toString(){
        return "Frame[id=" + id + ", tipos=" + Tipos.nome(tipo) + ", " + dados.length + "bytes]";
    }

    
}
