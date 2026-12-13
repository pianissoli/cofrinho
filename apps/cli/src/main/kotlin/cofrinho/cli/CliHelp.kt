package cofrinho.cli

fun printHelp() = println("""
Cofrinho offline ledger
  cofrinho                         open the interactive terminal interface
  cofrinho --db PATH               open PATH in the interactive interface
  cofrinho --help                  show this help without opening a ledger
  Every --month / --from defaults to the current month; --id accepts any unique ID prefix.
  setup --currency BRL [--scale 2]
  budget show [--month YYYY-MM] [--json]
  income add --name Salary --amount 5519.06 [--from YYYY-MM]
  income list [--month YYYY-MM]
  income change --id ID --amount 6000 [--from YYYY-MM]
  income rename --id ID --name Pay
  income delete --id ID
  income override --id ID [--month YYYY-MM] --amount 0
  income clear-override --id ID [--month YYYY-MM]
  income stop --id ID [--from YYYY-MM]      (alias: archive)
  income undo-stop --id ID
  investing set --rate 21[.5] [--from YYYY-MM]
  investing show [--month YYYY-MM]
  fixed add --name Rent --amount 2000 [--from YYYY-MM] [--payment credit|debit] [--day 1-31]
  fixed list [--month YYYY-MM]
  fixed change --id ID --amount 2100 [--from YYYY-MM] [--payment credit|debit]
  fixed rename --id ID --name Flat
  fixed day --id ID --day 5|none
  fixed delete --id ID
  fixed override --id ID [--month YYYY-MM] --amount 0
  fixed clear-override --id ID [--month YYYY-MM]
  fixed stop --id ID [--from YYYY-MM]       (alias: archive)
  fixed undo-stop --id ID
  (recurring is an alias of fixed)
  expense add --amount 42.90 [--date YYYY-MM-DD] [--payment credit|debit] [--description text]
  expense edit --id ID [--amount 42.90] [--date YYYY-MM-DD] [--payment credit|debit] [--description text]
  expense delete --id ID
  expense list [--month YYYY-MM]
  transfer export --file ledger.cofrinho
  transfer import --file ledger.cofrinho [--use-import|--keep-local]
  transfer resume
  backup list
  backup retry
  backup restore --file PATH --use-backup
""".trimIndent())
