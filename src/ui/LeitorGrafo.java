package ui;

import common.Etapa;
import common.Grafo;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

// Lê um grafo de um ficheiro de texto. Uma linha por etapa:
//
//   id tipo [dependencias...]
//
// Exemplo (grafo do enunciado):
//   1 A
//   2 B 1
//   3 C 1
//   4 A 2 3
//
// Só verifica o formato; a validação do grafo (ciclos, entrada, saída)

//transforma um ficheiro de texto num objeto Grafo
public final class LeitorGrafo {

    private LeitorGrafo() {}

    public static Grafo ler(String caminho) throws IOException {
        List<Etapa> etapas = new ArrayList<>();

        try (BufferedReader leitor = new BufferedReader(new FileReader(caminho))) {//abre o ficheiro para leitura
            String linha;
            int numeroLinha = 0;

            while ((linha = leitor.readLine()) != null) {
                numeroLinha++;
                linha = linha.trim();

                if (linha.isEmpty() || linha.startsWith("#")) {
                    continue;
                }

                String[] partes = linha.split("\\s+");//transforma 4 A 2 3 em ["4", "A", "2", "3"]
                if (partes.length < 2) {
                    throw new IOException("Linha " + numeroLinha + ": esperado 'id tipo [dependencias...]'");
                }

                try {
                    int id = Integer.parseInt(partes[0]);
                    String tipo = partes[1];
                    List<Integer> dependencias = new ArrayList<>();
                    for (int i = 2; i < partes.length; i++) {
                        dependencias.add(Integer.parseInt(partes[i]));
                    }
                    etapas.add(new Etapa(id, tipo, dependencias));
                } catch (NumberFormatException e) {
                    throw new IOException("Linha " + numeroLinha + ": o id e as dependencias tem de ser numeros");
                }
            }
        }

        if (etapas.isEmpty()) {
            throw new IOException("O ficheiro nao tem nenhuma etapa");
        }
        return new Grafo(etapas);
    }
}