package com.urbanmove.reservations.adapter.in.rest;

import java.util.List;

/** Página de resultados. PROVISIONAL: el formato de paginación común lo decide el grupo (api.md). */
record PageResponse<T>(List<T> items, int page, int size, long totalElements) {
}
