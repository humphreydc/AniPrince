package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.BrowseSort;
import com.example.aniprince.data.domain.KeywordIndexer;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Reads products: browsing for buyers, and a farmer's own products as the co-op listed them.
 * Co-op staff create and edit products, prices and stock outside the app, so there are no
 * product writes here. Buyers' stock changes happen in {@link OrderRepository}.
 */
public class ProductRepository {

    private static final int MAX_LIST = 100;
    /** Most active products Browse reads at once. */
    private static final int MAX_BROWSE = 500;

    private final FirebaseFirestore db;
    private final LongSupplier clock;

    public ProductRepository() {
        this(FirebaseFirestore.getInstance(), System::currentTimeMillis);
    }

    public ProductRepository(FirebaseFirestore db, LongSupplier clock) {
        this.db = db;
        this.clock = clock;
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
     * Active products filtered by category, unit, availability and a search word, in the chosen
     * order. Pass the last product id of a page as {@code after} for the next page.
     *
     * Firestore is asked only for status == ACTIVE (the rules require that filter). A single
     * equality filter needs no composite index, so this works without deploying indexes.
     * Filtering, sorting and paging happen on the phone in {@link BrowseSort#page}, which is
     * fine at co-op catalog size (up to {@link #MAX_BROWSE} active products).
     */
    public Task<List<Product>> browse(Commands.BrowseFilter f) {
        return Fs.background(() -> {
            List<Product> active = Fs.await(db.collection(Fs.PRODUCTS)
                    .whereEqualTo("status", ProductStatus.ACTIVE.name())
                    .limit(MAX_BROWSE)
                    .get()).toObjects(Product.class);
            return BrowseSort.page(active, f.category(), f.unit(), f.inStockOnly(),
                    KeywordIndexer.searchToken(f.search()), f.sort(), f.after(), f.limit());
        });
    }

    /**
     * All active products (up to {@link #MAX_BROWSE}), read once so Browse can filter, sort and
     * show them a screenful at a time on the phone without asking Firestore again. Single
     * equality filter, so no composite index is needed.
     */
    public Task<List<Product>> active() {
        return Fs.background(() -> Fs.await(db.collection(Fs.PRODUCTS)
                .whereEqualTo("status", ProductStatus.ACTIVE.name())
                .limit(MAX_BROWSE)
                .get()).toObjects(Product.class));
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
}
