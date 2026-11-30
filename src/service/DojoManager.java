package service;

import database.ConexaoDB;
import model.Aluno;
import model.Instrutor;
import model.Praticante;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class DojoManager {

    private static DojoManager instancia;

    private DojoManager() {
    }

    public static DojoManager getInstancia() {
        if (instancia == null) {
            instancia = new DojoManager();
        }
        return instancia;
    }

    public void cadastrarMembro(Praticante p) {
        String sql = """
                INSERT INTO praticantes (nome, faixa, graus, tipo, mensalidade_em_dia, salario)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = ConexaoDB.conectar();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, p.getNome());
            stmt.setString(2, p.getFaixa());
            stmt.setInt(3, p.getGraus());
            stmt.setString(4, p.getTipo());

            if (p instanceof Aluno a) {
                stmt.setBoolean(5, a.isMensalidadeEmDia());
                stmt.setDouble(6, 0.0);
            } else if (p instanceof Instrutor i) {
                stmt.setBoolean(5, true);
                stmt.setDouble(6, i.getSalario());
            } else {
                stmt.setBoolean(5, true);
                stmt.setDouble(6, 0.0);
            }

            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao cadastrar praticante: " + e.getMessage(), e);
        }
    }

    public List<Praticante> listarPraticantes() {
        List<Praticante> lista = new ArrayList<>();
        String sql = """
                SELECT p.nome, p.faixa, p.graus, p.tipo, p.mensalidade_em_dia, p.salario
                FROM praticantes p
                ORDER BY p.nome
                """;

        try (Connection conn = ConexaoDB.conectar();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                lista.add(montarPraticante(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao listar praticantes: " + e.getMessage(), e);
        }

        return lista;
    }

    public void listarTodos() {
        List<Praticante> membros = listarPraticantes();
        if (membros.isEmpty()) {
            System.out.println("Nenhum praticante cadastrado.");
            return;
        }
        for (Praticante p : membros) {
            p.exibirResumo();
        }
    }

    public Praticante buscarPorNome(String nome) {
        String sql = """
                SELECT p.nome, p.faixa, p.graus, p.tipo, p.mensalidade_em_dia, p.salario
                FROM praticantes p
                WHERE LOWER(p.nome) = LOWER(?)
                """;

        try (Connection conn = ConexaoDB.conectar();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, nome);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return montarPraticante(rs);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao buscar praticante: " + e.getMessage(), e);
        }

        return null;
    }

    public void promoverFaixa(String nome, String novaFaixa) {
        Praticante p = buscarPorNome(nome);
        if (p == null) {
            throw new IllegalArgumentException("Praticante não encontrado: " + nome);
        }

        p.promoverFaixa(novaFaixa);
        atualizarGraduacaoNoBanco(p);
    }

    public void adicionarGrau(String nome) {
        Praticante p = buscarPorNome(nome);
        if (p == null) {
            throw new IllegalArgumentException("Praticante não encontrado: " + nome);
        }

        p.adicionarGrau();
        atualizarGraduacaoNoBanco(p);
    }

    public void removerGrau(String nome) {
        Praticante p = buscarPorNome(nome);
        if (p == null) {
            throw new IllegalArgumentException("Praticante não encontrado: " + nome);
        }

        p.removerGrau();
        atualizarGraduacaoNoBanco(p);
    }

    public void atualizarMensalidade(String nome, boolean emDia) {
        Praticante p = buscarPorNome(nome);
        if (p == null) {
            throw new IllegalArgumentException("Praticante não encontrado: " + nome);
        }
        if (!(p instanceof Aluno)) {
            throw new IllegalArgumentException(nome + " é um instrutor e não possui mensalidade.");
        }

        String sql = """
                UPDATE praticantes
                SET mensalidade_em_dia = ?
                WHERE LOWER(nome) = LOWER(?)
                """;

        try (Connection conn = ConexaoDB.conectar();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setBoolean(1, emDia);
            stmt.setString(2, p.getNome());
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao atualizar mensalidade: " + e.getMessage(), e);
        }
    }

    public void removerMembro(String nome) {
        String sql = """
                DELETE
                FROM praticantes p
                WHERE LOWER(p.nome) = LOWER(?)
                """;

        try (Connection conn = ConexaoDB.conectar();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, nome);
            int linhas = stmt.executeUpdate();
            if (linhas == 0) {
                throw new IllegalArgumentException("Praticante não encontrado: " + nome);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao remover praticante: " + e.getMessage(), e);
        }
    }

    private void atualizarGraduacaoNoBanco(Praticante p) {
        String sql = """
                UPDATE praticantes
                SET faixa = ?, graus = ?
                WHERE LOWER(nome) = LOWER(?)
                """;

        try (Connection conn = ConexaoDB.conectar();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, p.getFaixa());
            stmt.setInt(2, p.getGraus());
            stmt.setString(3, p.getNome());
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao atualizar graduação: " + e.getMessage(), e);
        }
    }

    private Praticante montarPraticante(ResultSet rs) throws SQLException {
        String nome = rs.getString("nome");
        String faixa = rs.getString("faixa");
        int graus = rs.getInt("graus");
        String tipo = rs.getString("tipo");

        if ("INSTRUTOR".equalsIgnoreCase(tipo)) {
            double salario = rs.getDouble("salario");
            return new Instrutor(nome, faixa, graus, salario);
        } else {
            boolean emDia = rs.getBoolean("mensalidade_em_dia");
            return new Aluno(nome, faixa, graus, emDia);
        }
    }
}