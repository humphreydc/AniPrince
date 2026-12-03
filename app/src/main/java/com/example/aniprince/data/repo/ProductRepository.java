package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.AppRules;
import com.example.aniprince.data.domain.KeywordIndexer;
import com.example.aniprince.data.domain.Money;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.domain.StockLevel;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.FarmProfile;
import com.example.aniprince.data.model.HarvestEntry;
import com.example.aniprince.data.model.InventoryMovement;
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Unit;
import com.example.aniprince.data.model.UserProfile;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Transaction;
import com.google.firebase.firestore.WriteBatch;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;
import java.util.function.LongSupplier;

/**
 * Farmer product and harvest management, plus browsing for buyers. Stock only changes here and in
 * {@link OrderRepository}, always together with an inventory movement.
 */
public class ProductRepository {

    private static final int MAX_PHOTOS = 5;
    private static final int MAX_LIST = 100;
    private static final long TWO_YEARS_MILLIS = 2L * 366 * 24 * 60 * 60 * 1000;

    private final FirebaseFirestore db;
    private final LongSupplier clock;

    public ProductRepository() {
        this(FirebaseFirestore.getInstance(), System::currentTimeMillis);
    }

    public ProductRepository(FirebaseFirestore db, LongSupplier clock) {
        this.db = db;
        this.clock = clock;
    }

    // ---------------------------------------------------------------------------------- writes

    /** Lists a new product with its first harvest. The category must be one the farmer declared. */
    public Task<Product> create(AuthUser user, Commands.NewProduct cmd) {
        return Fs.background(() -> {
            AuthUser farmer = user.requireFarmer();
            if (cmd == null || cmd.category() == null) {
                throw AppException.invalid("Choose a category");
            }
            if (cmd.unit() == null) {
                throw AppException.invalid("Choose a selling unit");
            }
            UserProfile profile = Fs.await(db.collection(Fs.USERS).document(farmer.uid()).get()).toObject(UserProfile.class);
            if (profile == null || profile.getFarmProfile() == null) {
                throw AppException.forbidden("Complete your farm profile before listing products");
            }
            FarmProfile farm = profile.getFarmProfile();
            if (!farm.getProducedCategories().contains(cmd.category())) {
                throw AppException.forbidden("Your farm profile does not list " + cmd.category().label()
                        + " as something you produce. Update your farm profile first.");
            }
            String harvestDate = harvestDay(cmd.harvestDate());
            long initial = cmd.initialQuantity() == null || cmd.initialQuantity().signum() == 0
                    ? 0 : Qty.require(cmd.initialQuantity(), cmd.unit(), "Harvest quantity");

            DocumentReference ref = db.collection(Fs.PRODUCTS).document();
            Product p = new Product();
            p.setId(ref.getId());
            p.setFarmerId(farmer.uid());
            p.setFarmerName(profile.getFullName());
            p.setFarmName(farm.getFarmName());
            p.setFarmMunicipality(farm.getMunicipality());
            p.setFarmProvince(farm.getProvince());
            p.setCategory(cmd.category());
            p.setUnit(cmd.unit());
            applyListing(p, cmd.name(), cmd.description(), cmd.price(), cmd.bulkPrice(), cmd.bulkMinQty(),
                    cmd.minOrderQty(), cmd.photoUrls());
            StockLevel stock = new StockLevel(initial, 0);
            p.setAvailableHundredths(stock.available());
            p.setReservedHundredths(0);
            p.setInStock(stock.inStock());
            p.setHarvestDate(harvestDate);
            p.setStatus(ProductStatus.ACTIVE);

            WriteBatch batch = db.batch();
            batch.set(ref, p);
            if (stock.inStock()) {
                DocumentReference harvestRef = ref.collection(Fs.HARVESTS).document();
                batch.set(harvestRef, harvest(p.getId(), harvestDate, initial, "Initial stock", farmer.uid()));
                batch.set(db.collection(Fs.MOVEMENTS).document(), Records.movement(p, MovementType.HARVEST_IN, initial,
                        stock, null, harvestRef.getId(), farmer.uid(), "Initial stock"));
            }
            Fs.await(batch.commit());
            return p;
        });
    }

    /** Edits the listing. Price changes never touch existing orders, whose prices are frozen. */
    public Task<Product> update(AuthUser user, String productId, Commands.ProductUpdate cmd) {
        return Fs.background(() -> {
            AuthUser farmer = user.requireFarmer();
            if (cmd == null) {
                throw AppException.invalid("Nothing to update");
            }
            return Fs.await(db.runTransaction((Transaction.Function<Product>) tx -> {
                DocumentReference ref = db.collection(Fs.PRODUCTS).document(productId);
                Product p = ownedActive(tx.get(ref), farmer);
                applyListing(p, cmd.name(), cmd.description(), cmd.price(), cmd.bulkPrice(), cmd.bulkMinQty(),
                        cmd.minOrderQty(), cmd.photoUrls());
                Map<String, Object> fields = new HashMap<>();
                fields.put("name", p.getName());
                fields.put("nameLower", p.getNameLower());
                fields.put("searchKeywords", p.getSearchKeywords());
                fields.put("description", p.getDescription());
                fields.put("priceCentavos", p.getPriceCentavos());
                fields.put("bulkPriceCentavos", p.getBulkPriceCentavos());
                fields.put("bulkMinHundredths", p.getBulkMinHundredths());
                fields.put("minOrderHundredths", p.getMinOrderHundredths());
                fields.put("photoUrls", p.getPhotoUrls());
                fields.put("updatedAt", FieldValue.serverTimestamp());
                tx.update(ref, fields);
                return p;
            }));
        });
    }

    /** Records a harvest: adds to available stock and keeps the latest harvest date on the product. */
    public Task<Product> addHarvest(AuthUser user, String productId, Commands.Harvest cmd) {
        return Fs.background(() -> {
            AuthUser farmer = user.requireFarmer();
            if (cmd == null) {
                throw AppException.invalid("Enter the harvest");
            }
            String harvestDate = harvestDay(cmd.harvestDate());
            String note = Fs.clean(cmd.note(), 200);
            return Fs.await(db.runTransaction((Transaction.Function<Product>) tx -> {
                DocumentReference ref = db.collection(Fs.PRODUCTS).document(productId);
                Product p = ownedActive(tx.get(ref), farmer);
                long qty = Qty.require(cmd.quantity(), p.getUnit(), "Harvest quantity");
                StockLevel after = new StockLevel(p.getAvailableHundredths(), p.getReservedHundredths()).restock(qty);
                String latest = p.getHarvestDate() == null || harvestDate.compareTo(p.getHarvestDate()) > 0
                        ? harvestDate : p.getHarvestDate();

                Map<String, Object> fields = Records.stockFields(after, p.getLastOrderId(), true);
                fields.put("harvestDate", latest);
                DocumentReference harvestRef = ref.collection(Fs.HARVESTS).document();
                tx.update(ref, fields);
                tx.set(harvestRef, harvest(p.getId(), harvestDate, qty, note, farmer.uid()));
                tx.set(db.collection(Fs.MOVEMENTS).document(), Records.movement(p, MovementType.HARVEST_IN, qty, after,
                        null, harvestRef.getId(), farmer.uid(), note));
                p.setAvailableHundredths(after.available());
                p.setInStock(after.inStock());
                p.setHarvestDate(latest);
                return p;
            }));
        });
    }

    /** Corrects stock by hand (recount, spoilage). Reserved stock is never touched here. */
    public Task<Product> adjustStock(AuthUser user, String productId, Commands.StockAdjustment cmd) {
        return Fs.background(() -> {
            AuthUser farmer = user.requireFarmer();
            if (cmd == null || cmd.type() == null || !cmd.type().isManualAdjustment()) {
                throw AppException.invalid("Choose ADJUST_IN, ADJUST_OUT or SPOILAGE_OUT");
            }
            String reason = Fs.required(cmd.reason(), 200, "Reason");
            return Fs.await(db.runTransaction((Transaction.Function<Product>) tx -> {
                DocumentReference ref = db.collection(Fs.PRODUCTS).document(productId);
                Product p = ownedActive(tx.get(ref), farmer);
                long qty = Qty.require(cmd.quantity(), p.getUnit(), "Quantity");
                StockLevel before = new StockLevel(p.getAvailableHundredths(), p.getReservedHundredths());
                StockLevel after = cmd.type() == MovementType.ADJUST_IN ? before.restock(qty) : before.remove(qty, p.getName());
                tx.update(ref, Records.stockFields(after, p.getLastOrderId(), true));
                tx.set(db.collection(Fs.MOVEMENTS).document(), Records.movement(p, cmd.type(), qty, after,
                        null, null, farmer.uid(), reason));
                p.setAvailableHundredths(after.available());
                p.setInStock(after.inStock());
                return p;
            }));
        });
    }

    /**
     * The farmer's "delete". Products are archived, never removed, because orders point at them.
     * Blocked while pending orders still hold some of its stock.
     */
    public Task<Product> archive(AuthUser user, String productId) {
        return Fs.background(() -> {
            AuthUser farmer = user.requireFarmer();
            return Fs.await(db.runTransaction((Transaction.Function<Product>) tx -> {
                DocumentReference ref = db.collection(Fs.PRODUCTS).document(productId);
                Product p = owned(tx.get(ref), farmer);
                if (p.getStatus() == ProductStatus.ARCHIVED) {
                    return p;
                }
                if (p.getReservedHundredths() > 0) {
                    throw new AppException(ErrorCode.INVALID_TRANSITION,
                            "Accept or reject the pending orders for " + p.getName() + " first");
                }
                Map<String, Object> fields = new HashMap<>();
                fields.put("status", ProductStatus.ARCHIVED.name());
                fields.put("inStock", false);
                fields.put("updatedAt", FieldValue.serverTimestamp());
                tx.update(ref, fields);
                p.setStatus(ProductStatus.ARCHIVED);
                p.setInStock(false);
                return p;
            }));
        });
    }

    // ----------------------------------------------------------------------------------- reads

    public Task<Product> get(String productId) {
        return Fs.background(() -> {
            Product p = Fs.await(db.collection(Fs.PRODUCTS).document(productId).get()).toObject(Product.class);
            if (p == null) {
                throw AppException.notFound("Product");
            }
            return p;
        });
    }

    /**
     * Active products filtered by category, unit, availability and a search word, sorted by name.
     * Pass the last product id of a page as {@code after} for the next page.
     */
    public Task<List<Product>> browse(Commands.BrowseFilter f) {
        return Fs.background(() -> {
            Query q = db.collection(Fs.PRODUCTS).whereEqualTo("status", ProductStatus.ACTIVE.name());
            if (f.category() != null) {
                q = q.whereEqualTo("category", f.category().name());
            }
            if (f.unit() != null) {
                q = q.whereEqualTo("unit", f.unit().name());
            }
            if (f.inStockOnly()) {
                q = q.whereEqualTo("inStock", true);
            }
            String token = KeywordIndexer.searchToken(f.search());
            if (token != null) {
                q = q.whereArrayContains("searchKeywords", token);
            }
            List<Product> list = Fs.await(q.get()).toObjects(Product.class);
            list.sort((a, b) -> Objects.compare(a.getNameLower(), b.getNameLower(), Comparator.nullsLast(Comparator.naturalOrder())));
            int max = f.limit() <= 0 ? 20 : Math.min(f.limit(), 50);
            return list.size() > max ? list.subList(0, max) : list;
        });
    }

    public Task<List<Product>> listMine(AuthUser user) {
        return Fs.background(() -> {
            List<Product> list = Fs.await(db.collection(Fs.PRODUCTS)
                    .whereEqualTo("farmerId", user.requireFarmer().uid())
                    .get()).toObjects(Product.class);
            list.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            return list.size() > MAX_LIST ? list.subList(0, MAX_LIST) : list;
        });
    }

    public Task<List<HarvestEntry>> harvests(AuthUser user, String productId) {
        return Fs.background(() -> {
            AuthUser farmer = user.requireFarmer();
            DocumentReference ref = db.collection(Fs.PRODUCTS).document(productId);
            owned(Fs.await(ref.get()), farmer);
            List<HarvestEntry> list = Fs.await(ref.collection(Fs.HARVESTS).get()).toObjects(HarvestEntry.class);
            list.sort((a, b) -> Objects.compare(b.getHarvestDate(), a.getHarvestDate(), Comparator.nullsLast(Comparator.naturalOrder())));
            return list.size() > MAX_LIST ? list.subList(0, MAX_LIST) : list;
        });
    }

    /** The farmer's inventory log, optionally for one product. Newest first. */
    public Task<List<InventoryMovement>> movements(AuthUser user, String productId, int limit) {
        return Fs.background(() -> {
            Query q = db.collection(Fs.MOVEMENTS).whereEqualTo("farmerId", user.requireFarmer().uid());
            if (productId != null && !productId.isEmpty()) {
                q = q.whereEqualTo("productId", productId);
            }
            List<InventoryMovement> list = Fs.await(q.get()).toObjects(InventoryMovement.class);
            list.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            int max = limit <= 0 ? 50 : Math.min(limit, MAX_LIST);
            return list.size() > max ? list.subList(0, max) : list;
        });
    }

    // --------------------------------------------------------------------------------- helpers

    /** Validates and copies the editable listing fields onto the product. Category and unit must be set. */
    private static void applyListing(Product p, String name, String description, BigDecimal price,
                                     BigDecimal bulkPrice, BigDecimal bulkMinQty, BigDecimal minOrderQty,
                                     List<String> photoUrls) {
        Unit unit = p.getUnit();
        String cleanName = Fs.required(name, 80, "Product name");
        if (cleanName.length() < 2) {
            throw AppException.invalid("Product name is too short");
        }
        p.setName(cleanName);
        p.setNameLower(KeywordIndexer.normalize(cleanName));
        p.setSearchKeywords(KeywordIndexer.keywords(cleanName, p.getCategory()));
        p.setDescription(Fs.clean(description, 1000));

        long priceCentavos = Money.toCentavos(price, "Price");
        p.setPriceCentavos(priceCentavos);

        long minOrder = minOrderQty == null ? 100 : Qty.require(minOrderQty, unit, "Minimum order");
        p.setMinOrderHundredths(minOrder);

        if ((bulkPrice == null) != (bulkMinQty == null)) {
            throw AppException.invalid("Set both the bulk price and the bulk minimum, or neither");
        }
        if (bulkPrice != null) {
            long bulkCentavos = Money.toCentavos(bulkPrice, "Bulk price");
            if (bulkCentavos >= priceCentavos) {
                throw AppException.invalid("The bulk price should be lower than the regular price");
            }
            long bulkMin = Qty.require(bulkMinQty, unit, "Bulk minimum");
            if (bulkMin < minOrder) {
                throw AppException.invalid("The bulk minimum cannot be below the minimum order");
            }
            p.setBulkPriceCentavos(bulkCentavos);
            p.setBulkMinHundredths(bulkMin);
        } else {
            p.setBulkPriceCentavos(null);
            p.setBulkMinHundredths(null);
        }

        List<String> photos = new ArrayList<>();
        if (photoUrls != null) {
            if (photoUrls.size() > MAX_PHOTOS) {
                throw AppException.invalid("Add at most " + MAX_PHOTOS + " photos");
            }
            for (String url : photoUrls) {
                if (url == null || !url.startsWith("https://") || url.length() > 500) {
                    throw AppException.invalid("Photo links must be https:// URLs");
                }
                photos.add(url);
            }
        }
        p.setPhotoUrls(photos);
    }

    /** Harvest date as yyyy-MM-dd in Philippine time; not in the future, not over two years old. */
    private String harvestDay(Date date) {
        if (date == null) {
            throw AppException.invalid("Harvest date is required");
        }
        SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        day.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
        long now = clock.getAsLong();
        String picked = day.format(date);
        if (picked.compareTo(day.format(new Date(now))) > 0) {
            throw AppException.invalid("Harvest date cannot be in the future");
        }
        if (date.getTime() < now - TWO_YEARS_MILLIS) {
            throw AppException.invalid("Harvest date is too far in the past");
        }
        return picked;
    }

    private static HarvestEntry harvest(String productId, String day, long qty, String note, String uid) {
        HarvestEntry h = new HarvestEntry();
        h.setProductId(productId);
        h.setHarvestDate(day);
        h.setQuantityHundredths(qty);
        h.setNote(note);
        h.setRecordedBy(uid);
        return h;
    }

    private static Product owned(DocumentSnapshot snap, AuthUser farmer) {
        Product p = snap.toObject(Product.class);
        if (p == null) {
            throw AppException.notFound("Product");
        }
        if (!farmer.uid().equals(p.getFarmerId())) {
            throw AppException.forbidden("This product belongs to another farmer");
        }
        return p;
    }

    private static Product ownedActive(DocumentSnapshot snap, AuthUser farmer) {
        Product p = owned(snap, farmer);
        if (p.getStatus() != ProductStatus.ACTIVE) {
            throw new AppException(ErrorCode.PRODUCT_UNAVAILABLE, p.getName() + " is archived");
        }
        return p;
    }
}
