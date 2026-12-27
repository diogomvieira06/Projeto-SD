package server;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/*
um objeto conexaoAgente representa uma conexao TCP aberta a um agente
guarda 3 coisas:
    -o Socket
    - um DataoutPutStream para enviar ao agente
    -um DataInputStrwam para receber do agente
*/

/*
dentro do executar vamos ter:
    -escreve no socket o número de strings e as strings do input;
    -faz flush, e os bytes seguem para o agente;
    -fica bloqueado à espera;
    -o agente processa e responde com as strings transformadas;
    -lê a resposta e devolve-a como List<String>.
*/

//nao e preciso locks, porque o GestorAgentes garante que so uma etapa a usa de cada vez
public class ConexaoAgente {
    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;

    public ConexaoAgente(String host, int porto) throws IOException{
        this.socket = new Socket(host, porto);
        this.in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        this.out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
    }

    //RPC -> envia o input ao agente e espera pelo output
    public List<String> executar(List<String> input) throws IOException{
        //envia o pedido -> nr de strings + strings
        out.writeInt(input.size());

        for(String s : input){
            out.writeUTF(s);
        }
        out.flush();//sem ele o pedido fica no buffer, o agente nunca o recebia


        //recebe o pedido -> nr de strings  + strings
        int n = in.readInt();//nr de strings
        if(n<0) throw new IOException("Resposta invalida do agente + " + n);

        List<String> output = new ArrayList<>(n);
        for(int i = 0; i < n; i++){
            output.add(in.readUTF());
        }
        return output;
    }

    public void close() throws IOException{
        socket.close();
    }
    
}
