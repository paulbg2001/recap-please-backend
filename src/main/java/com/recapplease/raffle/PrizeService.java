package com.recapplease.raffle;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** The prizes the organizer sets up. */
@Service
@Transactional
class PrizeService {

    private final PrizeRepository prizes;

    PrizeService(PrizeRepository prizes) {
        this.prizes = prizes;
    }

    @Transactional(readOnly = true)
    List<Prize> all() {
        return prizes.findAllByOrderBySortAscIdAsc();
    }

    @Transactional(readOnly = true)
    Prize withImage(long id) {
        Prize prize = find(id);
        if (prize.getImageType() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This prize has no image");
        }
        return prize;
    }

    /** image: null keeps none. A new prize goes to the end. */
    Prize create(PrizeRequest request, byte[] image) {
        int last = prizes.findAll().stream().mapToInt(Prize::getSort).max().orElse(0);
        return apply(new Prize(last + 1), request, image);
    }

    /** image: null keeps the old one. */
    Prize update(long id, PrizeRequest request, byte[] image) {
        return apply(find(id), request, image);
    }

    void delete(long id) {
        prizes.delete(find(id));
    }

    /** Every prize exactly once, in the new order. */
    List<Prize> order(List<Long> ids) {
        Map<Long, Prize> byId = prizes.findAll().stream().collect(Collectors.toMap(Prize::getId, Function.identity()));
        if (ids.size() != byId.size() || !new HashSet<>(ids).equals(byId.keySet())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Send every prize id once");
        }
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).setSort(i + 1);
        }
        return ids.stream().map(byId::get).toList();
    }

    private Prize apply(Prize prize, PrizeRequest request, byte[] image) {
        PrizeImage checked = image == null ? null : PrizeImage.of(image);
        prize.update(request.name().strip(), request.description(), request.sponsor(), request.quantity(),
                request.active() == null || request.active());
        if (checked != null) {
            prize.setImage(checked.bytes(), checked.contentType());
        }
        return prizes.save(prize);
    }

    private Prize find(long id) {
        return prizes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such prize"));
    }
}
