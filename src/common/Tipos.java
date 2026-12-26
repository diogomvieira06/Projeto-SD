package common;

public final class Tipos { 
    private Tipos (){}

    //pedidos cliente -> servidor
    public static final int REGISTAR = 1;
    public static final int LOGIN = 2;
    public static final int SUBMETER = 3;
    public static final int ESTADO_CLIENTE = 4;
    public static final int ADICIONAR_AGENTE = 5;
    public static final int REMOVER_AGENTE = 6;
    public static final int NOVA_JANELA_CLIENTE = 7;
    public static final int NOVA_JANELA_INSTITUICAO = 8;
    public static final int ESTADO_SISTEMA = 9;

    //respostas servidor -> cliente
    public static final int OK = 10;
    public static final int ERRO = 11;
    public static final int RESULTADO = 12;
    public static final int ESTADO = 13;

    //notificacoes servidor -> cliente
    public static final int BLOQUEADA = 14;
    public static final int RETOMADA = 15;


    public static String nome(int tipo){
        if (tipo == REGISTAR) return "REGISTAR";
        if (tipo == LOGIN) return "LOGIN";
        if(tipo == SUBMETER) return "SUBMETER";
        if (tipo == ESTADO_CLIENTE) return "ESTADO_CLIENTE";
        if (tipo == ADICIONAR_AGENTE) return "ADICIONAR_AGENTE";
        if (tipo == REMOVER_AGENTE) return "REMOVER_AGENTE";
        if (tipo == NOVA_JANELA_CLIENTE) return "NOVA_JANELA_CLIENTE";
        if( tipo == NOVA_JANELA_INSTITUICAO) return "NOVA_JANELA_INSTITUICAO";
        if (tipo == ESTADO_SISTEMA) return "ESTADO_SISTEMA";
        if(tipo == OK) return "OK";
        if (tipo == ERRO) return "ERRO";
        if (tipo == RESULTADO) return "RESULTADO";
        if (tipo == ESTADO) return "ESTADO";
        if (tipo == BLOQUEADA) return "BLOQUEADA";
        if (tipo == RETOMADA) return "RETOMADA";

        else return "Desconhecido";//para ja fica assim
    }
}
