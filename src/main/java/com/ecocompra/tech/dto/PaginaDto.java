package com.ecocompra.tech.dto;

import java.util.List;
import org.springframework.data.domain.Page;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description="Pagina estable de resultados. El numero de pagina empieza en cero.")
public record PaginaDto<T>(List<T> content,int number,int size,long totalElements,int totalPages,boolean first,boolean last) {
    public static <T> PaginaDto<T> de(Page<T> page) {
        return new PaginaDto<>(page.getContent(),page.getNumber(),page.getSize(),page.getTotalElements(),
                page.getTotalPages(),page.isFirst(),page.isLast());
    }
}
