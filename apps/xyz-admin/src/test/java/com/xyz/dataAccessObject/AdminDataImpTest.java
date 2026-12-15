package com.xyz.dataAccessObject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.xyz.AdminModule;

class AdminDataImpTest {

    private AdminDataAccessObject store;
    private AdminModule demo;

    @BeforeEach
    void setUp() {
        store = new AdminDataImp();
        demo = new AdminModule(2001, "DemoName", "demo.name@xyz.com", 28);
        store.create(demo);
    }

    /** The check from the original course sample, kept as a regression test. */
    @Test
    void createUserShouldWorkSuccessfully() {
        AdminModule result = store.read(2001);
        assertNotNull(result);
        assertEquals("DemoName", result.getUser_name());
        assertEquals("demo.name@xyz.com", result.getUser_emailId());
        assertEquals(28, result.getAge());
    }

    @Test
    void readMissingUserReturnsNull() {
        assertNull(store.read(9999));
    }

    @Test
    void createRejectsDuplicateId() {
        assertThrows(IllegalArgumentException.class,
                () -> store.create(new AdminModule(2001, "Other", "other@xyz.com", 30)));
    }

    @Test
    void createRejectsNull() {
        assertThrows(IllegalArgumentException.class, () -> store.create(null));
    }

    @Test
    void emailsAreUniqueIgnoringCase() {
        assertThrows(IllegalArgumentException.class, () -> store.add("Copy", "DEMO.Name@XYZ.com", 40));
        assertEquals(1, store.readAll().size());
    }

    @Test
    void addAssignsFirstIdToEmptyStore() {
        AdminDataAccessObject empty = new AdminDataImp();
        assertEquals(AdminDataImp.FIRST_ID, empty.add("A", "a@xyz.com", 20).getUser_id());
    }

    @Test
    void addAssignsNextIdAfterHighest() {
        assertEquals(2002, store.add("Next", "next@xyz.com", 25).getUser_id());
    }

    @Test
    void readAllReturnsUsersOrderedById() {
        store.create(new AdminModule(5, "Early", "early@xyz.com", 50));
        List<AdminModule> all = store.readAll();
        assertEquals(5, all.get(0).getUser_id());
        assertEquals(2001, all.get(1).getUser_id());
    }

    @Test
    void deleteByObjectRemovesUser() {
        store.delete(demo);
        assertNull(store.read(2001));
    }

    @Test
    void deleteByObjectIgnoresNullAndStaleCopies() {
        store.delete((AdminModule) null);
        store.delete(new AdminModule(2001, "Different object", "x@xyz.com", 1));
        assertNotNull(store.read(2001));
    }

    @Test
    void deleteByIdReportsWhetherUserExisted() {
        assertTrue(store.delete(2001));
        assertFalse(store.delete(2001));
        assertTrue(store.readAll().isEmpty());
    }
}
