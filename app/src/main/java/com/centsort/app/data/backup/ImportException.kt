package com.centsort.app.data.backup

sealed class ImportException(message: String) : Exception(message) {
    class UnsupportedSchema(val version: Int) :
        ImportException("unsupported schema: $version")

    class BadHeader(val file: String) :
        ImportException("bad header: $file")

    class NotAZip : ImportException("not a zip archive")

    class EmptyArchive : ImportException("empty archive")
}
