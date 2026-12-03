package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.AppRules;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.model.HarvestNotice;
import com.example.aniprince.data.model.MarketPrice;
import com.example.aniprince.data.model.Payout;
import com.example.aniprince.data.model.SaleLine;
import com.example.aniprince.data.model.UserProfile;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;
import java.util.function.LongSupplier;

/**
 * What a farmer can see and do in the app: read their sale lines, payouts and the market prices
 * co-op staff record, and send a harvest notice. Farmers cannot change products, prices or stock.
 */
public class FarmerRepository {

    private static final int MAX_LIST = 200;
    private static final long SIXTY_DAYS_MILLIS = 60L * 24 * 60 * 60 * 1000;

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

    /** Co-op and reference prices, by category then commodity. */
    public Task<List<MarketPrice>> marketPrices(AuthUser user) {
        return Fs.background(() -> {
            user.requireRegistered();
            List<MarketPrice> list = Fs.await(db.collection(Fs.MARKET_PRICES).get()).toObjects(MarketPrice.class);
            list.sort(Comparator.comparing((MarketPrice m) -> m.getCategory() == null ? 99 : m.getCategory().ordinal())
                    .thenComparing(MarketPrice::getCommodity, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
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

    /** Tells co-op staff what the farmer can deliver. Staff decide whether to add the stock. */
    public Task<HarvestNotice> sendHarvestNotice(AuthUser user, Commands.HarvestNoticeDraft cmd) {
        return Fs.background(() -> {
            AuthUser farmer = user.requireFarmer();
            if (cmd == null || cmd.category() == null) {
                throw AppException.invalid("Choose a category");
            }
            if (cmd.unit() == null) {
                throw AppException.invalid("Choose a unit");
            }
            String product = Fs.required(cmd.productName(), 80, "Product");
            long qty = Qty.require(cmd.quantity(), cmd.unit(), "Quantity");
            String day = deliveryDay(cmd.availableDate());
            UserProfile me = Fs.await(db.collection(Fs.USERS).document(farmer.uid()).get()).toObject(UserProfile.class);
            if (me == null || me.getFarmProfile() == null) {
                throw AppException.forbidden("Complete your farm profile first");
            }

            HarvestNotice n = new HarvestNotice();
            n.setFarmerId(farmer.uid());
            n.setFarmerName(me.getFullName());
            n.setFarmName(me.getFarmProfile().getFarmName());
            n.setProductName(product);
            n.setCategory(cmd.category());
            n.setUnit(cmd.unit());
            n.setQuantityHundredths(qty);
            n.setAvailableDate(day);
            n.setNote(Fs.clean(cmd.note(), 300));
            n.setStatus(HarvestNotice.NEW);
            DocumentReference ref = db.collection(Fs.HARVEST_NOTICES).document();
            Fs.await(ref.set(n));
            n.setId(ref.getId());
            return n;
        });
    }

    /** Delivery date as yyyy-MM-dd in Philippine time: today or later, within about two months. */
    private String deliveryDay(Date date) {
        if (date == null) {
            throw AppException.invalid("Choose when you can deliver");
        }
        SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        day.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
        long now = clock.getAsLong();
        String picked = day.format(date);
        if (picked.compareTo(day.format(new Date(now))) < 0) {
            throw AppException.invalid("The delivery date cannot be in the past");
        }
        if (date.getTime() > now + SIXTY_DAYS_MILLIS) {
            throw AppException.invalid("Choose a delivery date within the next two months");
        }
        return picked;
    }
}
