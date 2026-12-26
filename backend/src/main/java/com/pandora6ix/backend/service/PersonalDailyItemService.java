package com.pandora6ix.backend.service;

import static com.pandora6ix.backend.repository.BusinessDb.*;

import com.pandora6ix.backend.api.BusinessException;
import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.repository.BusinessDb;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PersonalDailyItemService {
    private final BusinessDb db;

    public PersonalDailyItemService(BusinessDb db) {
        this.db = db;
    }

    public Map<String, Object> list(IdentityService.Actor actor, String cursor, int requestedLimit) {
        int limit = Math.max(1, Math.min(requestedLimit, 100));
        if (cursor != null) checkId(cursor);
        List<Map<String, Object>> rows = cursor == null
                ? db.rows("SELECT * FROM personal_daily_item WHERE enterprise_id=? AND owner_user_id=? ORDER BY id LIMIT ?",
                        actor.enterpriseId(), actor.id(), limit + 1)
                : db.rows("SELECT * FROM personal_daily_item WHERE enterprise_id=? AND owner_user_id=? AND id>? ORDER BY id LIMIT ?",
                        actor.enterpriseId(), actor.id(), cursor, limit + 1);
        boolean more = rows.size() > limit;
        if (more) rows = rows.subList(0, limit);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (var row : rows) items.add(item(row));
        return fields("items", items, "nextCursor", more ? str(rows.getLast(), "id") : null);
    }

    public Map<String, Object> get(IdentityService.Actor actor, String id) {
        checkId(id);
        return item(owned(actor, id));
    }

    @Transactional
    public Map<String, Object> create(IdentityService.Actor actor, Contracts.PersonalDailyItemInput input) {
        validate(input, true);
        // The client keeps its original UUID during local-data migration. Repeating an upload
        // returns the existing item without overwriting a later edit from another device.
        var existing = db.optional("SELECT * FROM personal_daily_item WHERE enterprise_id=? AND owner_user_id=? AND id=?",
                actor.enterpriseId(), actor.id(), input.id());
        if (existing.isPresent()) return item(existing.get());
        try {
            db.update("INSERT INTO personal_daily_item(id,enterprise_id,owner_user_id,content,done,start_date,end_date,start_minute,end_minute) VALUES(?,?,?,?,?,?,?,?,?)",
                    input.id(), actor.enterpriseId(), actor.id(), input.content().trim(), input.done(),
                    input.date(), endDate(input), input.startMinute(), input.endMinute());
        } catch (DuplicateKeyException duplicate) {
            // An ID belonging to another account must never be read or changed.
            return get(actor, input.id());
        }
        return get(actor, input.id());
    }

    @Transactional
    public Map<String, Object> update(IdentityService.Actor actor, String id, Contracts.PersonalDailyItemInput input) {
        checkId(id);
        validate(input, false);
        if (!id.equals(input.id())) throw BusinessException.invalid("Item ID does not match path");
        int updated = db.update("UPDATE personal_daily_item SET content=?,done=?,start_date=?,end_date=?,start_minute=?,end_minute=?,updated_at=CURRENT_TIMESTAMP WHERE enterprise_id=? AND owner_user_id=? AND id=?",
                input.content().trim(), input.done(), input.date(), endDate(input), input.startMinute(),
                input.endMinute(), actor.enterpriseId(), actor.id(), id);
        if (updated != 1) throw BusinessException.missing();
        return get(actor, id);
    }

    @Transactional
    public Map<String, Object> delete(IdentityService.Actor actor, String id) {
        checkId(id);
        int deleted = db.update("DELETE FROM personal_daily_item WHERE enterprise_id=? AND owner_user_id=? AND id=?",
                actor.enterpriseId(), actor.id(), id);
        if (deleted != 1) throw BusinessException.missing();
        return fields("id", id, "deleted", true);
    }

    private Map<String, Object> owned(IdentityService.Actor actor, String id) {
        return db.one("SELECT * FROM personal_daily_item WHERE enterprise_id=? AND owner_user_id=? AND id=?",
                actor.enterpriseId(), actor.id(), id);
    }

    private static Map<String, Object> item(Map<String, Object> row) {
        return fields("id", str(row, "id"), "date", str(row, "start_date"),
                "content", str(row, "content"), "done", row.get("done"),
                "endDate", str(row, "end_date"), "startMinute", row.get("start_minute"),
                "endMinute", row.get("end_minute"));
    }

    private static LocalDate endDate(Contracts.PersonalDailyItemInput input) {
        return input.endDate() == null ? input.date() : input.endDate();
    }

    private static void checkId(String id) {
        try {
            if (!UUID.fromString(id).toString().equals(id)) throw new IllegalArgumentException();
        } catch (RuntimeException invalid) {
            throw BusinessException.invalid("id must be a UUID");
        }
    }

    private static void validate(Contracts.PersonalDailyItemInput input, boolean creating) {
        if (input == null) throw BusinessException.invalid("Item is required");
        if (creating) checkId(input.id());
        if (input.date() == null || input.date().getYear() < 1990 || input.date().getYear() > 2100)
            throw BusinessException.invalid("Invalid start date");
        LocalDate end = endDate(input);
        if (end.getYear() < 1990 || end.getYear() > 2100 || end.isBefore(input.date()))
            throw BusinessException.invalid("Invalid end date");
        if (input.content() == null || input.content().isBlank() || input.content().trim().length() > 20000)
            throw BusinessException.invalid("Content must contain 1-20000 characters");
        if (input.done() == null) throw BusinessException.invalid("Completion state is required");
        Integer start = input.startMinute(), finish = input.endMinute();
        if ((start == null) != (finish == null)) throw BusinessException.invalid("Both times are required");
        if (start != null && (start < 0 || start > 1439 || finish < 0 || finish > 1439
                || (end.equals(input.date()) && finish <= start)))
            throw BusinessException.invalid("Invalid time interval");
    }
}
