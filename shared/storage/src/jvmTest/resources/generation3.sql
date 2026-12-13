-- Frozen generation-3 schema (releases up to 0.1.6), used only by LedgerSchemaMigrationTest.
CREATE TABLE schema_marker (
    marker_id INTEGER NOT NULL PRIMARY KEY CHECK(marker_id = 1),
    generation INTEGER NOT NULL CHECK(generation = 3)
);
CREATE TABLE ledger_metadata (
    ledger_id TEXT NOT NULL PRIMARY KEY,
    currency_code TEXT NOT NULL,
    currency_scale INTEGER NOT NULL,
    revision INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE income_source (
    source_id TEXT NOT NULL PRIMARY KEY,
    name TEXT NOT NULL,
    stopped_from_month TEXT
);
CREATE TABLE income_schedule (
    schedule_id TEXT NOT NULL PRIMARY KEY,
    source_id TEXT NOT NULL REFERENCES income_source(source_id),
    starts_month TEXT NOT NULL,
    amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
    UNIQUE(source_id, starts_month)
);
CREATE TABLE income_override (
    override_id TEXT NOT NULL PRIMARY KEY,
    source_id TEXT NOT NULL REFERENCES income_source(source_id),
    budget_month TEXT NOT NULL,
    amount_minor INTEGER NOT NULL CHECK(amount_minor >= 0),
    UNIQUE(source_id, budget_month)
);
CREATE TABLE recurring_expense (
    recurring_expense_id TEXT NOT NULL PRIMARY KEY,
    name TEXT NOT NULL,
    stopped_from_month TEXT
);
CREATE TABLE recurring_expense_schedule (
    schedule_id TEXT NOT NULL PRIMARY KEY,
    recurring_expense_id TEXT NOT NULL REFERENCES recurring_expense(recurring_expense_id),
    starts_month TEXT NOT NULL,
    amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
    payment_method TEXT NOT NULL CHECK(payment_method IN ('CREDIT', 'DEBIT')),
    UNIQUE(recurring_expense_id, starts_month)
);
CREATE TABLE recurring_expense_override (
    override_id TEXT NOT NULL PRIMARY KEY,
    recurring_expense_id TEXT NOT NULL REFERENCES recurring_expense(recurring_expense_id),
    budget_month TEXT NOT NULL,
    amount_minor INTEGER NOT NULL CHECK(amount_minor >= 0),
    UNIQUE(recurring_expense_id, budget_month)
);
CREATE TABLE expense (
    expense_id TEXT NOT NULL PRIMARY KEY,
    amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
    occurred_on TEXT NOT NULL,
    payment_method TEXT NOT NULL CHECK(payment_method IN ('CREDIT', 'DEBIT')),
    description TEXT
);
CREATE TABLE transfer_state (
    state_id INTEGER NOT NULL PRIMARY KEY CHECK(state_id = 1),
    checkpoint_id TEXT,
    parent_checkpoint_id TEXT,
    payload_digest TEXT,
    revision INTEGER NOT NULL DEFAULT 0,
    handed_off INTEGER NOT NULL DEFAULT 0 CHECK(handed_off IN (0, 1)),
    staged_payload TEXT
);
CREATE TABLE backup_receipt (
    backup_id TEXT NOT NULL PRIMARY KEY,
    created_at TEXT NOT NULL,
    kind TEXT NOT NULL CHECK(kind IN ('DAILY', 'PRE_OPERATION', 'CONFLICT')),
    path TEXT NOT NULL,
    pinned INTEGER NOT NULL DEFAULT 0 CHECK(pinned IN (0, 1))
);
CREATE TABLE transfer_receipt (
    checkpoint_id TEXT NOT NULL PRIMARY KEY,
    payload_digest TEXT NOT NULL
);
