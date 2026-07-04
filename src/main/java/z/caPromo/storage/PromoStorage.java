package z.caPromo.storage;

import z.caPromo.model.PromoCode;

import java.util.Collection;
import java.util.UUID;

public interface PromoStorage {

    void init();

    void close();

    boolean exists(String id);

    PromoCode get(String id);

    Collection<PromoCode> getAll();

    void save(PromoCode code);

    void delete(String id);

    void registerUse(String id, UUID uuid);

    int getPlayerUses(String id, UUID uuid);
}
