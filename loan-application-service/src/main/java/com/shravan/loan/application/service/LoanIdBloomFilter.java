package com.shravan.loan.application.service;

import com.shravan.loan.application.repository.LoanApplicationRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.BitSet;
import java.util.List;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoanIdBloomFilter {

    private static final int BIT_ARRAY_SIZE = 100_000;
    private static final int[] HASH_SEEDS = {7, 31, 97};

    private final BitSet bitSet = new BitSet(BIT_ARRAY_SIZE);
    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private final LoanApplicationRepository repository;

    @PostConstruct
    public void warmUpFromDatabase() {
        List<String> existingIds = repository.findAllLoanIds();
        existingIds.forEach(this::add);
        log.info("BloomFilter initialized with {} existing loan IDs", existingIds.size());
    }

    public void add(String loanId) {
        if (loanId == null) return;
        lock.writeLock().lock();
        try {
            for (int seed : HASH_SEEDS) {
                bitSet.set(hash(loanId, seed));
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    public boolean mightContain(String loanId) {
        if (loanId == null) return false;
        lock.readLock().lock();
        try {
            for (int seed : HASH_SEEDS) {
                if (!bitSet.get(hash(loanId, seed))) {
                    return false; // 100% guarantee: yeh ID kabhi bani hi nahi!
                }
            }
            return true; // Shayad exist karti hai
        } finally {
            lock.readLock().unlock();
        }
    }

    private int hash(String value, int seed) {
        int h = 0;
        for (int i = 0; i < value.length(); i++) {
            h = seed * h + value.charAt(i);
        }
        return (h & 0x7fffffff) % BIT_ARRAY_SIZE;
    }
}