package com.centsort.app.data.backup

object BackupFormat {
    const val FILE_CATEGORIES = "categories.csv"
    const val FILE_TRANSACTIONS = "transactions.csv"
    const val FILE_RECEIPTS = "receipts.csv"
    const val FILE_LINE_ITEMS = "line_items.csv"
    const val FILE_BUDGETS = "budgets.csv"
    const val FILE_ACCOUNTS = "accounts.csv"
    const val FILE_TRANSFERS = "transfers.csv"
    const val FILE_RECURRING = "recurring_payments.csv"
    const val FILE_GOALS = "savings_goals.csv"
    const val FILE_META = "meta.json"

    const val HEADER_CATEGORIES =
        "id;name;type;icon;color;sort_order;is_archived;is_system;created_at;updated_at"
    const val HEADER_TRANSACTIONS =
        "id;type;amount_kopecks;category_id;date_epoch_day;note;source;receipt_id;account_id;created_at;updated_at;author_name;is_deleted"
    const val HEADER_TRANSACTIONS_V4 =
        "id;type;amount_kopecks;category_id;date_epoch_day;note;source;receipt_id;account_id;created_at;updated_at"
    const val HEADER_RECEIPTS =
        "id;source;fn;fd;fp;seller_name;seller_inn;total_kopecks;purchase_at;raw_json;status;created_at;updated_at"
    const val HEADER_LINE_ITEMS =
        "id;receipt_id;name;quantity_x1000;price_kopecks;total_kopecks;category_id;sort_order"
    const val HEADER_BUDGETS =
        "id;category_id;year;month;limit_kopecks;notify_on_exceed;created_at;updated_at"
    const val HEADER_ACCOUNTS =
        "id;name;type;initial_balance_kopecks;color;icon;sort_order;is_archived;is_system;created_at;updated_at;is_shared"
    const val HEADER_ACCOUNTS_V4 =
        "id;name;type;initial_balance_kopecks;color;icon;sort_order;is_archived;is_system;created_at;updated_at"
    const val HEADER_TRANSFERS =
        "id;from_account_id;to_account_id;amount_kopecks;date_epoch_day;note;created_at;updated_at"
    const val HEADER_RECURRING =
        "id;title;type;amount_kopecks;account_id;category_id;note;frequency;day_of_month;next_run_epoch_day;auto_create;is_active;created_at;updated_at"
    const val HEADER_GOALS =
        "id;name;target_kopecks;saved_kopecks;target_epoch_day;account_id;icon;color;created_at;updated_at"
}
