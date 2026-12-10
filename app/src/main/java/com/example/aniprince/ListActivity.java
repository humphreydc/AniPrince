package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.KeywordIndexer;
import com.example.aniprince.data.domain.TransactionFilter;
import com.example.aniprince.data.model.InventoryMovement;
import com.example.aniprince.data.model.MarketPrice;
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.Notification;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.TransactionRecord;
import com.example.aniprince.data.repo.FarmerRepository;
import com.example.aniprince.data.repo.NotificationRepository;
import com.example.aniprince.data.repo.OrderRepository;

/**
 * One screen for three simple lists: notifications, a buyer's transaction records, and market
 * prices (co-op prices next to DA / PSA reference prices).
 */
public class ListActivity extends BaseActivity {

    private static final String EXTRA_MODE = "mode";
    private static final String NOTIFICATIONS = "notifications";
    private static final String TRANSACTIONS = "transactions";
    private static final String MARKET_PRICES = "marketPrices";
    private static final String UNSOLD = "unsold";

    private final NotificationRepository notifications = new NotificationRepository();
    private final OrderRepository orders = new OrderRepository();
    private final FarmerRepository farmer = new FarmerRepository();

    /** Transaction records as loaded, before the search and chip filter. */
    private List<TransactionRecord> allTransactions = new ArrayList<>();
    private TransactionFilter.Kind transactionKind = TransactionFilter.Kind.ALL;
    /** Unsold goods as loaded, before the search and chip filter. */
    private List<InventoryMovement> allUnsold = new ArrayList<>();
    /** Unsold chip: null = All, otherwise RETURNED or SPOILED. */
    private MovementType unsoldType;
    /** Market prices as loaded, before the search and chip filter. */
    private List<MarketPrice> allPrices = new ArrayList<>();
    /** Market price chip: null = All, otherwise MarketPrice.RETAIL or FARMGATE. */
    private String priceKind;

    static void openNotifications(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, NOTIFICATIONS));
    }

    static void openTransactions(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, TRANSACTIONS));
    }

    static void openUnsold(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, UNSOLD));
    }

    static void openMarketPrices(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, MARKET_PRICES));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        Refresh.attach(this, this::refresh);
        String mode = getIntent().getStringExtra(EXTRA_MODE);
        String title = switch (mode == null ? NOTIFICATIONS : mode) {
            case TRANSACTIONS -> getString(R.string.list_title_transactions);
            case MARKET_PRICES -> getString(R.string.list_title_market_prices);
            case UNSOLD -> getString(R.string.unsold_title);
            default -> getString(R.string.list_title_notifications);
        };
        Ui.topBar(this, title);
        if (TRANSACTIONS.equals(mode)) {
            setUpTransactionFilters();
        } else if (UNSOLD.equals(mode)) {
            setUpUnsoldFilters();
        } else if (MARKET_PRICES.equals(mode)) {
            setUpPriceFilters();
        }
    }

    /** Search by crop name; chips All / Market (retail) / Farmgate. */
    private void setUpPriceFilters() {
        findViewById(R.id.llListFilters).setVisibility(View.VISIBLE);
        EditText search = findViewById(R.id.etListSearch);
        search.setHint(R.string.market_search_hint);
        liveSearch(search, this::showPrices);

        LinearLayout row = findViewById(R.id.llListChips);
        List<View> chips = new ArrayList<>();
        String[] kinds = {null, MarketPrice.RETAIL, MarketPrice.FARMGATE};
        int[] labels = {R.string.market_filter_all, R.string.market_kind_retail, R.string.market_kind_farmgate};
        for (int i = 0; i < kinds.length; i++) {
            String kind = kinds[i];
            TextView chip = (TextView) LayoutInflater.from(this).inflate(R.layout.view_filter_chip, row, false);
            chip.setText(labels[i]);
            chip.setOnClickListener(v -> {
                priceKind = kind;
                Ui.select(chips, chip);
                showPrices();
            });
            row.addView(chip);
            chips.add(chip);
        }
        Ui.select(chips, chips.get(0));
    }

    /** Runs show 300 ms after the last keystroke, and on the keyboard's search key. */
    private void liveSearch(EditText search, Runnable show) {
        Ui.searchBox(this, search, show);
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                search.removeCallbacks(show);
                search.postDelayed(show, 300);
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
    }

    /** Same search box and chip row as transactions: search by product, chips All / Returned / Spoiled. */
    private void setUpUnsoldFilters() {
        findViewById(R.id.llListFilters).setVisibility(View.VISIBLE);
        EditText search = findViewById(R.id.etListSearch);
        search.setHint(R.string.unsold_search_hint);
        Ui.searchBox(this, search, this::showUnsold);
        Runnable liveSearch = this::showUnsold;
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                search.removeCallbacks(liveSearch);
                search.postDelayed(liveSearch, 300);
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });

        LinearLayout row = findViewById(R.id.llListChips);
        List<View> chips = new ArrayList<>();
        MovementType[] types = {null, MovementType.RETURNED, MovementType.SPOILED};
        int[] labels = {R.string.unsold_filter_all, R.string.unsold_returned, R.string.unsold_spoiled};
        for (int i = 0; i < types.length; i++) {
            MovementType type = types[i];
            TextView chip = (TextView) LayoutInflater.from(this).inflate(R.layout.view_filter_chip, row, false);
            chip.setText(labels[i]);
            chip.setOnClickListener(v -> {
                unsoldType = type;
                Ui.select(chips, chip);
                showUnsold();
            });
            row.addView(chip);
            chips.add(chip);
        }
        Ui.select(chips, chips.get(0));
    }

    /** Search box (live, like Browse) and one row of chips for the kind of record. */
    private void setUpTransactionFilters() {
        findViewById(R.id.llListFilters).setVisibility(View.VISIBLE);
        EditText search = findViewById(R.id.etListSearch);
        Ui.searchBox(this, search, this::showTransactions);
        Runnable liveSearch = this::showTransactions;
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                search.removeCallbacks(liveSearch);
                search.postDelayed(liveSearch, 300);
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });

        LinearLayout row = findViewById(R.id.llListChips);
        List<View> chips = new ArrayList<>();
        for (TransactionFilter.Kind kind : TransactionFilter.Kind.values()) {
            TextView chip = (TextView) LayoutInflater.from(this).inflate(R.layout.view_filter_chip, row, false);
            chip.setText(kindLabel(kind));
            chip.setOnClickListener(v -> {
                transactionKind = kind;
                Ui.select(chips, chip);
                showTransactions();
            });
            row.addView(chip);
            chips.add(chip);
        }
        Ui.select(chips, chips.get(transactionKind.ordinal()));
    }

    private String kindLabel(TransactionFilter.Kind kind) {
        return getString(switch (kind) {
            case ALL -> R.string.transactions_filter_all;
            case PAYMENTS -> R.string.transactions_filter_payments;
            case PLACED -> R.string.transactions_filter_placed;
            case IN_PROGRESS -> R.string.transactions_filter_in_progress;
            case COMPLETED -> R.string.transactions_filter_completed;
            case CANCELLED -> R.string.transactions_filter_cancelled;
            case REFUNDS -> R.string.transactions_filter_refunds;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        String mode = getIntent().getStringExtra(EXTRA_MODE);
        Session.require(this, user -> {
            if (TRANSACTIONS.equals(mode)) {
                loadTransactions(user);
            } else if (UNSOLD.equals(mode)) {
                loadUnsold(user);
            } else if (MARKET_PRICES.equals(mode)) {
                loadMarketPrices(user);
            } else {
                loadNotifications(user);
            }
        });
    }

    private LinearLayout list() {
        LinearLayout list = findViewById(R.id.llList);
        list.removeAllViews();
        return list;
    }

    private void hint(String text) {
        TextView hint = findViewById(R.id.tvListHint);
        hint.setText(text);
        hint.setVisibility(View.VISIBLE);
    }

    private void loadNotifications(AuthUser user) {
        notifications.list(user, false, 100).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            LinearLayout list = list();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            LazyRows.<Notification>show(list, t.getResult(), (l, n) -> {
                View row = Rows.row(l, n.getTitle(), n.getMessage(), Ui.date(n.getCreatedAt()));
                Ui.weight(row.findViewById(R.id.tvRowTitle), !n.isRead());
                row.setOnClickListener(v -> {
                    if (!n.isRead()) {
                        notifications.markRead(user, n.getId());
                    }
                    if (n.getOrderId() != null && user.role() != Role.FARMER) {
                        OrderDetailActivity.open(this, n.getOrderId());
                    }
                });
            });
            Ui.empty(this, list, t.getResult().isEmpty());
        });
    }

    private void loadTransactions(AuthUser user) {
        hint(getString(R.string.list_hint_transactions));
        orders.transactions(user, OrderRepository.MAX_TRANSACTIONS).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                list();
                Ui.error(this, t.getException());
                return;
            }
            allTransactions = new ArrayList<>(t.getResult());
            showTransactions();
        });
    }

    /** Shows the loaded records that match the search box and the selected chip. */
    private void showTransactions() {
        LinearLayout list = findViewById(R.id.llList);
        List<TransactionRecord> shown = TransactionFilter.apply(allTransactions, transactionKind,
                Ui.text(findViewById(R.id.etListSearch)));
        LazyRows.<TransactionRecord>show(list, shown, (l, r) -> {
            View row = Rows.row(l, TransactionFilter.label(r.getType()) + " · " + r.getOrderNo(),
                    r.getTxnNo() + "\n" + Ui.date(r.getCreatedAt()), Ui.money(r.getAmountCentavos()));
            row.setOnClickListener(v -> OrderDetailActivity.open(this, r.getOrderId()));
        });
        TextView empty = findViewById(R.id.tvEmpty);
        empty.setText(allTransactions.isEmpty() ? R.string.list_nothing_here_yet : R.string.transactions_no_match);
        Ui.empty(this, list, shown.isEmpty());
    }

    /** Farmers: goods given back to them or thrown away (logged by the association as stock movements). */
    private void loadUnsold(AuthUser user) {
        hint(getString(R.string.unsold_hint));
        farmer.unsold(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                list();
                Ui.error(this, t.getException());
                return;
            }
            allUnsold = new ArrayList<>(t.getResult());
            showUnsold();
        });
    }

    /** Shows the loaded unsold goods that match the search box and the selected chip. */
    private void showUnsold() {
        LinearLayout list = findViewById(R.id.llList);
        String query = KeywordIndexer.normalize(Ui.text(findViewById(R.id.etListSearch)));
        List<InventoryMovement> shown = new ArrayList<>();
        for (InventoryMovement m : allUnsold) {
            // Spoiled covers every non-returned kind (SPOILED and the older SPOILAGE_OUT), as the rows label it.
            boolean returned = m.getType() == MovementType.RETURNED;
            boolean typeOk = unsoldType == null || (unsoldType == MovementType.RETURNED) == returned;
            if (typeOk && matches(query, m.getProductName(), m.getReason())) {
                shown.add(m);
            }
        }
        LazyRows.<InventoryMovement>show(list, shown, (l, m) -> {
            String what = getString(m.getType() == MovementType.RETURNED ? R.string.unsold_returned : R.string.unsold_spoiled);
            Rows.row(l, m.getProductName(), what + (m.getReason() == null ? "" : " · " + m.getReason()) + "\n"
                    + Ui.date(m.getAt() != null ? m.getAt() : m.getCreatedAt()),
                    Ui.qty(m.getQuantityHundredths(), m.getUnit()));
        });
        TextView empty = findViewById(R.id.tvEmpty);
        empty.setText(allUnsold.isEmpty() ? R.string.list_nothing_here_yet : R.string.unsold_no_match);
        Ui.empty(this, list, shown.isEmpty());
    }

    /** True when every word of the (normalized) query appears in one of the texts. */
    private static boolean matches(String query, String... texts) {
        if (query.isEmpty()) {
            return true;
        }
        StringBuilder all = new StringBuilder();
        for (String t : texts) {
            if (t != null) {
                all.append(t).append(' ');
            }
        }
        String haystack = KeywordIndexer.normalize(all.toString());
        for (String word : query.split(" ")) {
            if (!haystack.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private void loadMarketPrices(AuthUser user) {
        farmer.marketPrices(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                list();
                Ui.error(this, t.getException());
                return;
            }
            allPrices = new ArrayList<>(t.getResult());
            String location = null;
            for (MarketPrice m : allPrices) {
                if (m.getKind() != null && m.getLocation() != null) {
                    location = m.getLocation();
                    break;
                }
            }
            hint(location == null ? getString(R.string.list_hint_market_prices)
                    : getString(R.string.market_hint_psa, location));
            showPrices();
        });
    }

    /** Shows the loaded prices that match the search box and the selected chip. */
    private void showPrices() {
        LinearLayout list = findViewById(R.id.llList);
        String query = KeywordIndexer.normalize(Ui.text(findViewById(R.id.etListSearch)));
        List<MarketPrice> shown = new ArrayList<>();
        for (MarketPrice m : allPrices) {
            boolean kindOk = priceKind == null || priceKind.equals(m.getKind());
            if (kindOk && matches(query, m.getCommodity())) {
                shown.add(m);
            }
        }
        LazyRows.<MarketPrice>show(list, shown, (l, m) -> {
            if (m.getKind() != null) {
                psaRow(l, m);
            } else {
                coopRow(l, m);
            }
        });
        TextView empty = findViewById(R.id.tvEmpty);
        empty.setText(allPrices.isEmpty() ? R.string.market_none_yet : R.string.market_no_match);
        Ui.empty(this, list, shown.isEmpty());
    }

    /** "Ampalaya" · "Market price · October 2026 / Up ₱5.00 from September" · "₱120.00 / kg". */
    private void psaRow(LinearLayout l, MarketPrice m) {
        Long price = m.getReferencePriceCentavos();
        String sub = getString(MarketPrice.FARMGATE.equals(m.getKind()) ? R.string.market_kind_farmgate_long
                : R.string.market_kind_retail_long) + " · " + monthYear(m.getPeriod());
        Long before = m.getPreviousReferencePriceCentavos();
        if (price != null && before != null && m.getPreviousPeriod() != null) {
            long diff = price - before;
            String month = monthOnly(m.getPreviousPeriod());
            sub += "\n" + (diff == 0 ? getString(R.string.market_change_same, month)
                    : getString(diff > 0 ? R.string.market_change_up : R.string.market_change_down, Ui.money(Math.abs(diff)), month));
        }
        Rows.row(l, m.getCategory(), m.getCommodity(), sub, price == null ? "" : Ui.price(price, m.getUnit()));
    }

    /** A price entered by co-op staff: the co-op price next to its reference price. */
    private void coopRow(LinearLayout l, MarketPrice m) {
        String unit = m.getUnit() == null ? "" : " / " + m.getUnit().symbol();
        Long coop = m.getCoopPriceCentavos();
        String sub;
        if (m.getReferencePriceCentavos() == null) {
            sub = getString(R.string.market_no_reference);
        } else {
            String source = m.getReferenceSource() == null ? getString(R.string.market_reference_default) : m.getReferenceSource();
            if (coop == null) {
                sub = source + ": " + Ui.money(m.getReferencePriceCentavos()) + unit;
            } else {
                long diff = coop - m.getReferencePriceCentavos();
                String compare = diff == 0 ? getString(R.string.market_same)
                        : getString(diff > 0 ? R.string.market_above : R.string.market_below, Ui.money(Math.abs(diff)));
                sub = getString(R.string.market_reference, source, Ui.money(m.getReferencePriceCentavos()) + unit, compare);
            }
        }
        if (m.getAsOf() != null) {
            sub += "\n" + getString(R.string.market_as_of, Ui.isoDay(m.getAsOf()));
        }
        Rows.row(l, m.getCategory(), m.getCommodity(), sub,
                coop == null ? "" : getString(R.string.market_coop_price, Ui.money(coop) + unit));
    }

    /** "2026-10" → "October 2026" (Tagalog month names when the app is in Tagalog). */
    private String monthYear(String period) {
        if (period == null || period.length() < 7) {
            return period == null ? "" : period;
        }
        return monthOnly(period) + " " + period.substring(0, 4);
    }

    /** "2026-09" → "September". */
    private String monthOnly(String period) {
        try {
            int month = Integer.parseInt(period.substring(5, 7));
            return getResources().getStringArray(R.array.month_names)[month - 1];
        } catch (RuntimeException e) {
            return period;
        }
    }
}
