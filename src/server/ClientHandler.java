package server;

import common.Frame;
import common.Mensagens;
import common.Tipos;
import java.io.EOFException;
import java.io.IOException;
import java.io.UTFDataFormatException;
import java.net.Socket;

public class ClientHandler implements Runnable {
    private enum EstadoSessao {
        NAO_AUTENTICADO,
        CLIENTE,
        ADMIN
    }

    private final Socket cliente;
    private final GestorUtilizadores gestor;
    private final GestorInstituicoes gestorInstituicoes;
    private final GestorAgentes gestorAgentes;
    private final GestorTokens gestorTokens;
    private final GestorTarefas gestorTarefas;
    private final String adminUser;
    private final String adminPassword;
  
    private EstadoSessao estado = EstadoSessao.NAO_AUTENTICADO;
    private String nomeUtilizador;
    private String instituicaoUtilizador;

    public ClientHandler(Socket cliente, GestorUtilizadores gestor, GestorInstituicoes gestorInstituicoes,
                         GestorAgentes gestorAgentes, GestorTokens gestorTokens, GestorTarefas gestorTarefas,
                         String adminUser, String adminPassword) {
        this.cliente = cliente;
        this.gestor = gestor;
        this.gestorInstituicoes = gestorInstituicoes;
        this.gestorAgentes = gestorAgentes;
        this.gestorTokens = gestorTokens;
        this.gestorTarefas = gestorTarefas;
        this.adminUser = adminUser;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run() {
        System.out.println("A atender cliente: " + cliente.getInetAddress());
        SessaoCliente sessao = null;

        try {
            sessao = new SessaoCliente(cliente);
            sessao.iniciarEscritor();

            while (true) {
                Frame frame = sessao.receber();
                processarFrame(sessao, frame);
            }
        } catch (EOFException e) {
            System.out.println("Cliente desligou-se: " + cliente.getInetAddress());
        } catch (IOException e) {
            System.err.println("Ligação com o cliente terminada: " + e.getMessage());
        } finally {
            if (sessao != null) {
                sessao.fechar();
                sessao.aguardarEscritor();
            } else {
                try {
                    cliente.close();
                } catch (IOException e) {
                    System.err.println("Erro ao fechar a ligação com o cliente: " + e.getMessage());
                }
            }
        }
    }

    private void processarFrame(SessaoCliente sessao, Frame frame) throws IOException {
        int id = frame.getId();
        int tipo = frame.getTipo();

        switch (tipo) {
            case Tipos.REGISTAR -> tratarRegisto(sessao, id, frame.getDados());
            case Tipos.LOGIN -> tratarLogin(sessao, id, frame.getDados());
            case Tipos.SUBMETER ->
                tratarSubmissao(sessao, id, frame.getDados());

            case Tipos.ESTADO_CLIENTE -> tratarEstadoCliente(sessao, id);
            case Tipos.ADICIONAR_AGENTE -> tratarAdicionarAgente(sessao, id, frame.getDados());
            case Tipos.REMOVER_AGENTE -> tratarRemoverAgente(sessao, id, frame.getDados());
            case Tipos.NOVA_JANELA_CLIENTE -> tratarNovaJanela(sessao, id, frame.getDados(), true);
            case Tipos.NOVA_JANELA_INSTITUICAO -> tratarNovaJanela(sessao, id, frame.getDados(), false);
            case Tipos.ESTADO_SISTEMA -> tratarEstadoSistema(sessao, id);
            default -> {
                if (estado == EstadoSessao.NAO_AUTENTICADO) {
                    enviarErro(sessao, id, "Nao autenticado");
                } else {
                    enviarErro(sessao, id, "Tipo de pedido desconhecido: " + tipo);
                }
            }
        }
    }

    private void tratarRegisto(SessaoCliente sessao, int id, byte[] dados) throws IOException {
        if (estado != EstadoSessao.NAO_AUTENTICADO) {
            enviarErro(sessao, id, "Sessao ja autenticada");
            return;
        }

        String[] credenciais = lerCredenciais(sessao, id, dados);
        if (credenciais == null) {
            return;
        }

        String nome = credenciais[0].trim();
        String password = credenciais[1];
        String instituicao = credenciais[2].trim();

        if (nome.isEmpty() || password.isEmpty() || instituicao.isEmpty()) {
            enviarErro(sessao, id, "Nome, password e instituicao sao obrigatorios");
            return;
        }
        if (nome.equals(adminUser)) {
            enviarErro(sessao, id, "Nome de utilizador reservado");
            return;
        }

        boolean registado = gestor.registar(nome, password, instituicao);
        if (registado) {
            System.out.println("Utilizador registado: " + nome + " (" + instituicao + ")");
            enviarOk(sessao, id, "Registo efetuado com sucesso");
        } else {
            enviarErro(sessao, id, "Utilizador ja existe");
        }
    }

    private void tratarLogin(SessaoCliente sessao, int id, byte[] dados) throws IOException {
        if (estado != EstadoSessao.NAO_AUTENTICADO) {
            enviarErro(sessao, id, "Sessao ja autenticada");
            return;
        }

        String[] credenciais = lerCredenciais(sessao, id, dados);
        if (credenciais == null) {
            return;
        }

        String nome = credenciais[0].trim();
        String password = credenciais[1];
        String instituicao = credenciais[2].trim();

        if (nome.isEmpty() || password.isEmpty()) {
            enviarErro(sessao, id, "Nome e password sao obrigatorios");
            return;
        }

        if (nome.equals(adminUser)) {
            if (adminPassword.equals(password)) {
                estado = EstadoSessao.ADMIN;
                nomeUtilizador = nome;
                instituicaoUtilizador = "";
                System.out.println("Administrador autenticado: " + nome);
                enviarOk(sessao, id, "ADMIN");
            } else {
                enviarErro(sessao, id, "Credenciais invalidas");
            }
            return;
        }

        if (instituicao.isEmpty()) {
            enviarErro(sessao, id, "Instituicao e obrigatoria para clientes");
            return;
        }

        if (gestor.autenticar(nome, password, instituicao)) {
            estado = EstadoSessao.CLIENTE;
            nomeUtilizador = nome;
            instituicaoUtilizador = instituicao;
            System.out.println("Cliente autenticado: " + nome + " (" + instituicao + ")");
            enviarOk(sessao, id, "CLIENTE");
        } else {
            enviarErro(sessao, id, "Credenciais invalidas");
        }
    }

    private void tratarAdicionarAgente(SessaoCliente sessao, int id, byte[] dados) throws IOException{
        if (estado == EstadoSessao.NAO_AUTENTICADO){
            enviarErro(sessao, id, "Nao Autenticado");
            return;
        }
        if(estado != EstadoSessao.ADMIN){
            enviarErro(sessao, id, "Acesso reservado ao administrador");
            return;
        }

        Mensagens.PedidoAgente pedido;
        try{
            pedido = Mensagens.desserializarPedidoAgente(dados);
        } catch (EOFException | UTFDataFormatException e){
            enviarErro(sessao, id, "Formato de pedido de agente invalido");
            return;
        }

        String tipo = pedido.tipo().trim();//trim é para evitar espaços em branco no inicio ou fim do tipo, retorna uma nova string sem espacos
        String host = pedido.host().trim();
        int porto = pedido.porto();
        int n = pedido.numConexoes();

        //validar no servidor
        if(tipo.isEmpty() || host.isEmpty()){
            enviarErro(sessao, id, "Tipo e host sao obrigatorios");
            return;
        }

        if(porto < 1 || porto > 65535){
            enviarErro(sessao, id, "porto invalido:" + porto);
            return;
        }

        if(n <= 0){
            enviarErro(sessao, id, "N tem que ser positivo");
            return;
        }

        //uma falha a ligar ao agente nao pode fechar a sessao ao admin
        String erro = null;
        try{
            gestorAgentes.registar(tipo, host, porto, n);
        } catch (IOException e) {
            erro = e.getMessage();
        }

        if(erro == null){
            System.out.println("Agente registado: " + tipo + " em " + host + ": " + porto + "( N= " + n + ")");
            enviarOk(sessao, id, "Agente registado");
        } else {
            enviarErro(sessao, id, erro);
        }
    }

    private void tratarRemoverAgente(SessaoCliente sessao, int id, byte[] dados) throws IOException {
        if (estado == EstadoSessao.NAO_AUTENTICADO) {
            enviarErro(sessao, id, "Nao autenticado");
            return;
        }
        if (estado != EstadoSessao.ADMIN) {
            enviarErro(sessao, id, "Acesso reservado ao administrador");
            return;
        }

        Mensagens.IdAgente idAgente;
        try {
            idAgente = Mensagens.desserializarIdAgente(dados);
        } catch (EOFException | UTFDataFormatException e) {
            enviarErro(sessao, id, "Formato de identificacao do agente invalido");
            return;
        }

        String host = idAgente.host().trim();
        int porto = idAgente.porto();

        if (host.isEmpty()) {
            enviarErro(sessao, id, "Host e obrigatorio");
            return;
        }
        if (porto < 1 || porto > 65535) {
            enviarErro(sessao, id, "Porto invalido: " + porto);
            return;
        }

        try {
            int fechadas = gestorAgentes.remover(host, porto);
            System.out.println("Agente removido: " + host + ":" + porto + " (" + fechadas + " conexoes fechadas)");
            enviarOk(sessao, id, "Agente removido (" + fechadas + " conexoes fechadas)");
        } catch (IOException e) {
            enviarErro(sessao, id, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            enviarErro(sessao, id, "Remocao do agente interrompida");
        }
    }

    private void tratarNovaJanela(SessaoCliente sessao, int id, byte[] dados, boolean isCliente) throws IOException {
        if (estado == EstadoSessao.NAO_AUTENTICADO) {
            enviarErro(sessao, id, "Nao autenticado");
            return;
        }
        if (estado != EstadoSessao.ADMIN) {
            enviarErro(sessao, id, "Acesso reservado ao administrador");
            return;
        }

        String alvo;
        try {
            alvo = Mensagens.desserializarString(dados).trim();
        } catch (EOFException | UTFDataFormatException e) {
            enviarErro(sessao, id, "Formato de pedido de nova janela invalido");
            return;
        }

        if (alvo.isEmpty()) {
            enviarErro(sessao, id, (isCliente ? "Cliente" : "Instituicao") + " e obrigatorio");
            return;
        }

        int acordados;
        if (isCliente) {
            if (!gestor.existe(alvo)) {
                enviarErro(sessao, id, "Cliente nao existe: " + alvo);
                return;
            }
            acordados = gestorTokens.novaJanelaCliente(alvo);
            System.out.println("Nova janela iniciada para cliente " + alvo + " (etapas retomadas: " + acordados + ")");
            enviarOk(sessao, id, "Nova janela iniciada para cliente " + alvo + " (" + acordados + " etapas retomadas)");
        } else {
            if (!gestorInstituicoes.existe(alvo)) {
                enviarErro(sessao, id, "Instituicao nao existe: " + alvo);
                return;
            }
            acordados = gestorTokens.novaJanelaInstituicao(alvo);
            System.out.println("Nova janela iniciada para instituicao " + alvo + " (etapas retomadas: " + acordados + ")");
            enviarOk(sessao, id, "Nova janela iniciada para instituicao " + alvo + " (" + acordados + " etapas retomadas)");
        }
    }

    private String[] lerCredenciais(SessaoCliente sessao, int id, byte[] dados) throws IOException {
        try {
            return Mensagens.desserializarCredenciais(dados);
        } catch (EOFException | UTFDataFormatException e) { // dados terminaram antes do esperado ou não estão em UTF-8
            enviarErro(sessao, id, "Formato de credenciais invalido");
            return null;
        }
    }

    private void tratarEstadoCliente(SessaoCliente sessao, int id) throws IOException {
        if (estado == EstadoSessao.NAO_AUTENTICADO) {
            enviarErro(sessao, id, "Nao autenticado");
            return;
        }
        if (estado != EstadoSessao.CLIENTE) {
            enviarErro(sessao, id, "Operacao reservada a clientes");
            return;
        }

        GestorTokens.ConsumoCliente consumo = gestorTokens.consultarConsumo(nomeUtilizador, instituicaoUtilizador);
        var tarefas = gestorTarefas.listarPorCliente(nomeUtilizador);
        Mensagens.EstadoCliente resp = new Mensagens.EstadoCliente(
            consumo.custoEtapa(),
            consumo.usadoCliente(),
            consumo.limiteCliente(),
            consumo.usadoInstituicao(),
            consumo.limiteInstituicao(),
            tarefas
        );
        sessao.enviar(new Frame(id, Tipos.ESTADO, Mensagens.serializarEstadoCliente(resp)));
    }

    private void tratarEstadoSistema(SessaoCliente sessao, int id) throws IOException {
        if (estado == EstadoSessao.NAO_AUTENTICADO) {
            enviarErro(sessao, id, "Nao autenticado");
            return;
        }
        if (estado != EstadoSessao.ADMIN) {
            enviarErro(sessao, id, "Acesso reservado ao administrador");
            return;
        }

        GestorTokens.SnapshotTokens snap = gestorTokens.snapshot();
        var agentes = gestorAgentes.listarAgentes();
        var tarefas = gestorTarefas.listarTodas();
        Mensagens.EstadoSistema resp = new Mensagens.EstadoSistema(
            snap.custoEtapa(),
            snap.limiteCliente(),
            snap.limiteInstituicao(),
            snap.pedidosEmEspera(),
            agentes,
            tarefas,
            snap.consumoClientes(),
            snap.consumoInstituicoes()
        );
        sessao.enviar(new Frame(id, Tipos.ESTADO, Mensagens.serializarEstadoSistema(resp)));
    }

    private void enviarOk(SessaoCliente sessao, int id, String mensagem) throws IOException {
        sessao.enviar(new Frame(id, Tipos.OK, Mensagens.serializarString(mensagem)));
    }

    private void enviarErro(SessaoCliente sessao, int id, String mensagem) throws IOException {
        sessao.enviar(new Frame(id, Tipos.ERRO, Mensagens.serializarString(mensagem)));
    }
    // Recebe e valida uma tarefa submetida pelo cliente.
    private void tratarSubmissao(SessaoCliente sessao, int id, byte[] dados)
            throws IOException {
            
        if (estado == EstadoSessao.NAO_AUTENTICADO) {
            enviarErro(sessao, id, "Nao autenticado");
            return;
        }
    
        if (estado != EstadoSessao.CLIENTE) {
            enviarErro(sessao, id, "Operacao reservada a clientes");
            return;
        }
    
        Mensagens.PedidoSubmissao pedido;
    
        try {
            pedido = Mensagens.desserializarPedidoSubmissao(dados);
        } catch (IOException e) {
            enviarErro(sessao, id, "Formato de submissao invalido");
            return;
        }
    
        // Verifica se o grafo é válido.
        try {
            pedido.grafo().validar();
        } catch (IllegalArgumentException e) {
            enviarErro(sessao, id, e.getMessage());
            return;
        }
    
        // Verifica se existem agentes para todos os tipos de etapas.
        for (String tipo : pedido.grafo().getTipos()) {
            if (!gestorAgentes.temAgentes(tipo)) {
                enviarErro(sessao, id, "Nao existem agentes do tipo " + tipo);
                return;
            }
        }
    
        ExecucaoTarefa execucao = new ExecucaoTarefa(pedido.grafo(), pedido.inputs(), sessao, id, gestorAgentes, gestorTokens, gestorTarefas, nomeUtilizador, instituicaoUtilizador);
        execucao.iniciar();
    }
}
