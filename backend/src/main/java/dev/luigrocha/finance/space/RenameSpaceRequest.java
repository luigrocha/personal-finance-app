package dev.luigrocha.finance.space;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code PATCH /api/v1/spaces/{spaceId}}. */
public record RenameSpaceRequest(@NotBlank @Size(max = 120) String name) {
}
