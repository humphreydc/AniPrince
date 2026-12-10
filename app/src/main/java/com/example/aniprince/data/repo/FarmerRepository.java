package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.model.HarvestNotice;
import com.example.aniprince.data.model.InventoryMovement;
import com.example.aniprince.data.model.MarketPrice;
import com.example.aniprince.data.model.Payout;
import com.example.aniprince.data.model.SaleLine;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * What a farmer can see and do in the app: read their sale lines, payouts and the market prices
 * co-op staff record, and send a harvest notice. Farmers cannot change products, prices or stock.
 */
public class FarmerRepository {

    private static final int MAX_LIST = 200;

    private final FirebaseFirestore db;
    private final LongSupplier clock;

    public FarmerRepository() {
        this(FirebaseFirestore.getInstance(), System::currentTimeMillis);
    }

    public FarmerRepository(FirebaseFirestore db, LongSupplier clock) {
        this.db = db;
        this.clock = clock;
    }

    /** Every sale line of this farmer, newest first. */
    public Task<List<SaleLine>> sales(AuthUser user) {
        return Fs.background(() -> {
            List<SaleLine> list = Fs.await(db.collection(Fs.SALES)
                    .whereEqualTo("farmerId", user.requireFarmer().uid())
                    .get()).toObjects(SaleLine.class);
            list.sort((a, b) -> Objects.compare(b.getSoldAt(), a.getSoldAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            return list;
        });
    }

    /** This farmer's payouts, newest first. */
    public Task<List<Payout>> payouts(AuthUser user) {
        return Fs.background(() -> {
            List<Payout> list = Fs.await(db.collection(Fs.PAYOUTS)
                    .whereEqualTo("farmerId", user.requireFarmer().uid())
                    .get()).toObjects(Payout.class);
            list.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            return list.size() > MAX_LIST ? list.subList(0, MAX_LIST) : list;
        });
    }

    /**
     * Co-op prices first, then the PSA market prices by commodity, retail before farmgate, so one
     * crop's prices sit together.
     */
    public Task<List<MarketPrice>> marketPrices(AuthUser user) {
        return Fs.background(() -> {
            user.requireRegistered();
            List<MarketPrice> list = Fs.await(db.collection(Fs.MARKET_PRICES).get()).toObjects(MarketPrice.class);
            list.sort(Comparator.comparing((MarketPrice m) -> m.getKind() == null ? 0 : 1)
                    .thenComparing(MarketPrice::getCommodity, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                    .thenComparing(m -> MarketPrice.FARMGATE.equals(m.getKind()) ? 1 : 0));
            return list;
        });
    }

    /** The harvest notices this farmer has sent, newest first. */
    public Task<List<HarvestNotice>> harvestNotices(AuthUser user) {
        return Fs.background(() -> {
            List<HarvestNotice> list = Fs.await(db.collection(Fs.HARVEST_NOTICES)
                    .whereEqualTo("farmerId", user.requireFarmer().uid())
                    .get()).toObjects(HarvestNotice.class);
            list.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            return list.size() > MAX_LIST ? list.subList(0, MAX_LIST) : list;
        });
    }

    /** Goods the association returned to this farmer or threw away, newest first. */
    public Task<List<InventoryMovement>> unsold(AuthUser user) {
        return Fs.background(() -> {
            List<InventoryMovement> out = new ArrayList<>();
            for (InventoryMovement m : Fs.await(db.collection(Fs.MOVEMENTS)
                    .whereEqualTo("farmerId", user.requireFarmer().uid())
                    .get()).toObjects(InventoryMovement.class)) {
                if (m.getType() != null && m.getType().isUnsold()) {
                    out.add(m);
                }
            }
            out.sort((a, b) -> Objects.compare(when(b), when(a), Comparator.nullsLast(Comparator.naturalOrder())));
            return out.size() > MAX_LIST ? out.subList(0, MAX_LIST) : out;
        });
    }

    private static Timestamp when(InventoryMovement m) {
        return m.getAt() != null ? m.getAt() : m.getCreatedAt();
    }
}
