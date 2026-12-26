package br.com.condomais.portaria.dto;

import br.com.condomais.auth.model.Usuario;

import java.util.UUID;

/**
 * Possível destinatário de encomenda, para a portaria casar o nome da etiqueta com um morador.
 * Só o necessário para identificar a pessoa e a unidade: nunca CPF, senha, e-mail ou telefone.
 */
public record DestinatarioEncomendaDTO(
        UUID usuarioId,
        String nome,
        UUID apartamentoId,
        String apartamentoNumero,
        UUID torreId,       // nulo nos modelos EDIFICIO (unidade sem torre) e quando a unidade não tem torre
        String torreNome
) {
    public static DestinatarioEncomendaDTO from(Usuario usuario) {
        var apartamento = usuario.getApartamento();
        var torre = apartamento.getTorre();
        return new DestinatarioEncomendaDTO(
                usuario.getId(),
                usuario.getNome(),
                apartamento.getId(),
                apartamento.getNumero(),
                torre != null ? torre.getId() : null,
                torre != null ? torre.getNome() : null
        );
    }
}
