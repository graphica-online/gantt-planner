package online.graphica.gantt.web;

/** Метаданные файла. Содержимое остаётся в приватном Supabase Storage. */
record AssetRecord(long id, long ownerId, String objectPath, String mimeType, long sizeBytes, String kind) {
}
