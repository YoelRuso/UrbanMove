package com.urbanmove.reservations.adapter.in.rest;

import java.util.List;

/** Página de resultados con el formato común acordado (docs/06-estandares/api.md). */
record PageResponse<T>(List<T> items, int page, int size, long total) {
}
