package com.answerscripts.admin;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;

import org.springframework.stereotype.Service;

@Service
public class SystemStatusService {

    public RuntimeStatus getStatus() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        return new RuntimeStatus(
                ManagementFactory.getRuntimeMXBean().getUptime(),
                heap.getUsed(),
                heap.getCommitted(),
                heap.getMax(),
                Runtime.getRuntime().availableProcessors());
    }

    public record RuntimeStatus(
            long uptimeMillis,
            long heapUsedBytes,
            long heapCommittedBytes,
            long heapMaxBytes,
            int availableProcessors) {}
}
