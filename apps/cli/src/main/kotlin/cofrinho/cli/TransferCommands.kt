package cofrinho.cli

import cofrinho.finance.TransferState
import cofrinho.transfer.Checkpoint
import cofrinho.transfer.ImportDecision
import cofrinho.transfer.PortableLedgerCodec
import cofrinho.transfer.TransferPolicy
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.UUID

internal fun runTransfer(ctx: CliContext) {
    when (ctx.args.next()) {
        "export" -> exportLedger(ctx)
        "import" -> importLedger(ctx)
        "resume" -> resumeEditing(ctx)
        else -> throw CliException("Missing transfer operation; expected export, import, or resume")
    }
}

internal fun runBackup(ctx: CliContext) {
    when (ctx.args.next()) {
        "list" -> ctx.session.backups.ordinaryBackups().forEach { ctx.out(it.toString()) }
        "retry" -> { ctx.session.backups.afterFinancialEdit(); ctx.out("Daily backup complete") }
        "restore" -> restoreBackup(ctx, Path.of(ctx.args.require("--file")), ctx.args.flag("--use-backup"))
        else -> throw CliException("Missing backup operation; expected list, retry, or restore --file PATH --use-backup")
    }
}

private fun restoreBackup(ctx: CliContext, source: Path, confirmed: Boolean) {
    if (!confirmed) throw CliException("Restoring backup '$source' requires --use-backup after review")
    if (!Files.isRegularFile(source)) throw CliException("Backup '$source' does not exist; expected a readable SQLite backup file")
    val restored = JdbcLedgerStore(source).read()
    ctx.session.backups.beforeOperation("restore")
    ctx.session.store.replaceWithTransferState(restored, TransferState(revision = restored.revision, handedOff = true))
    ctx.out("Restored ${source.toAbsolutePath()}; run transfer resume after confirming the recovery warning")
}

private fun exportLedger(ctx: CliContext) {
    val destination = Path.of(ctx.args.require("--file"))
    val state = ctx.session.store.readTransferState()
    val contents = if (state.handedOff && state.stagedPayload != null) state.stagedPayload else stageHandoff(ctx, state)
    Files.createDirectories(destination.toAbsolutePath().parent)
    Files.writeString(destination, contents)
    ctx.out("Exported ${destination.toAbsolutePath()}")
}

private fun stageHandoff(ctx: CliContext, state: TransferState): String {
    ctx.requireEditable()
    val store = ctx.session.store
    val ledger = store.read()
    val snapshot = PortableLedgerCodec.snapshot(ledger, UUID.randomUUID().toString(), state.checkpointId, ctx.session.clock.nowUtc())
    return PortableLedgerCodec.encode(snapshot).also { payload ->
        val digest = sha256(payload)
        store.writeTransferState(TransferState(snapshot.checkpointId, snapshot.parentCheckpointId, digest, ledger.revision, true, payload))
        store.writeTransferReceipt(snapshot.checkpointId, digest)
    }
}

private fun importLedger(ctx: CliContext) {
    val store = ctx.session.store
    val source = Path.of(ctx.args.require("--file"))
    val useImport = ctx.args.flag("--use-import")
    val keepLocal = ctx.args.flag("--keep-local")
    val contents = readImport(source)
    val incoming = PortableLedgerCodec.decode(contents)
    val state = store.readTransferState()
    val digest = sha256(contents)
    rejectCheckpointReuse(state, incoming.checkpointId, digest)
    val checkpoint = state.checkpointId?.let { Checkpoint(it, state.parentCheckpointId, state.payloadDigest.orEmpty(), state.revision) }
    val current = store.read()
    val inspection = TransferPolicy().inspect(current, checkpoint, incoming, digest, store.readTransferReceipts())
    if (inspection.decision == ImportDecision.NO_OP) return ctx.out("This checkpoint was already imported; no changes made")
    requireChoice(inspection.decision, useImport, keepLocal)
    if (keepLocal) return keepLocalLedger(ctx, inspection.decision, contents)
    if (inspection.decision == ImportDecision.CONFLICT) preserveConflict(ctx, contents)
    ctx.session.backups.beforeOperation("import")
    val imported = inspection.incoming.copy(revision = nextRevision(current.revision))
    store.replaceWithTransferStateAndReceipt(imported, TransferState(incoming.checkpointId, incoming.parentCheckpointId, digest, imported.revision, false, null), incoming.checkpointId, digest)
    ctx.out("Imported ${incoming.checkpointId}")
}

private fun keepLocalLedger(ctx: CliContext, decision: ImportDecision, contents: String) {
    if (decision == ImportDecision.CONFLICT) ctx.session.backups.preserveLocalConflict()
    ctx.session.backups.preserveConflict(contents, "incoming")
    ctx.out("Kept this device's ledger; incoming file was preserved")
}

private fun preserveConflict(ctx: CliContext, contents: String) {
    ctx.session.backups.preserveLocalConflict()
    ctx.session.backups.preserveConflict(contents, "incoming")
}

private fun readImport(source: Path): String {
    if (Files.size(source) > 8_000_000L) throw CliException("Import file '$source' is too large; expected at most 8000000 bytes")
    return Files.readString(source)
}

private fun rejectCheckpointReuse(state: TransferState, checkpointId: String, digest: String) {
    if (state.checkpointId == checkpointId && state.payloadDigest != null && state.payloadDigest != digest) throw CliException("Checkpoint '$checkpointId' was reused with different bytes; expected the original payload")
}

private fun requireChoice(decision: ImportDecision, useImport: Boolean, keepLocal: Boolean) {
    if (decision == ImportDecision.CONFLICT && !useImport && !keepLocal) throw CliException("Conflicting ledger history; review the file, then rerun with --use-import or --keep-local")
}

private fun resumeEditing(ctx: CliContext) {
    val state = ctx.session.store.readTransferState()
    if (!state.handedOff) return ctx.out("This ledger is already editable")
    ctx.session.store.writeTransferState(state.copy(handedOff = false, stagedPayload = null))
    ctx.out("Editing resumed on this device; future imports may require a conflict choice")
}

private fun nextRevision(current: Long): Long {
    if (current == Long.MAX_VALUE) throw CliException("Revision '$current' cannot advance; expected a lower signed 64-bit revision")
    return current + 1L
}

private fun sha256(contents: String): String = MessageDigest.getInstance("SHA-256").digest(contents.toByteArray()).joinToString("") { "%02x".format(it) }
