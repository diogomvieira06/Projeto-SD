package tests;

import server.ConexaoAgente;
import java.util.List;

public class TesteAgente {
    public static void main(String[] args) throws Exception {
        ConexaoAgente c = new ConexaoAgente("localhost", 9002);

        System.out.println(c.executar(List.of("ola", "mundo")));  // esperado: [ola->B, mundo->B]
        System.out.println(c.executar(List.of("outra vez")));     // reutilização: [outra vez->B]

        c.close();
    }
}