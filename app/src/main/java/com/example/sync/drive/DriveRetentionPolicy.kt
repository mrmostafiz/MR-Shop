package com.example.sync.drive

data class RetentionPlan(
    val filesToDelete: List<DriveFileItem>,
    val insufficientStorage: Boolean
)

object DriveRetentionPolicy {
    const val MAX_DAILY_BACKUPS = 30
    const val MAX_MONTHLY_BACKUPS = 12
    const val MAX_WEEKLY_BACKUPS = 12
    const val MAX_MANUAL_BACKUPS = 30

    /**
     * Computes which existing Drive backups can be safely pruned while guaranteeing:
     * 1. Retention caps: 30 latest DAILY, 12 latest MONTHLY, 12 latest WEEKLY, 30 latest MANUAL.
     * 2. Protected / pinned backups are NEVER automatically deleted.
     * 3. The ONLY remaining valid backup is NEVER deleted (when reserveSlotForIncoming == false
     *    or post-upload pruning runs).
     */
    fun evaluate(
        existingFiles: List<DriveFileItem>,
        incomingTier: String,
        incomingSizeBytes: Long,
        quotaUsedBytes: Long,
        quotaLimitBytes: Long,
        reserveSlotForIncoming: Boolean = true,
        protectedFileIds: Set<String> = emptySet()
    ): RetentionPlan {
        val toDelete = linkedMapOf<String, DriveFileItem>()
        val validFiles = existingFiles.filter { it.sizeBytes > 0L }

        fun isProtected(item: DriveFileItem): Boolean =
            item.isProtected || item.id in protectedFileIds

        fun pruneTier(tierName: String, maxToKeep: Int) {
            val tierFiles = validFiles
                .filter { it.tier.equals(tierName, ignoreCase = true) }
                .sortedByDescending { it.createdTimeMs }

            val keepCount = if (reserveSlotForIncoming && incomingTier.equals(tierName, ignoreCase = true)) {
                (maxToKeep - 1).coerceAtLeast(1)
            } else {
                maxToKeep
            }

            if (tierFiles.size > keepCount) {
                tierFiles.drop(keepCount).forEach { file ->
                    if (!isProtected(file)) {
                        toDelete[file.id] = file
                    }
                }
            }
        }

        pruneTier("DAILY", MAX_DAILY_BACKUPS)
        pruneTier("MONTHLY", MAX_MONTHLY_BACKUPS)
        pruneTier("WEEKLY", MAX_WEEKLY_BACKUPS)
        pruneTier("MANUAL", MAX_MANUAL_BACKUPS)

        // Ensure we NEVER delete all valid backups (keep at least 1 if incoming is not yet uploaded)
        val totalValidCount = validFiles.size
        if (!reserveSlotForIncoming && totalValidCount > 0 && toDelete.size >= totalValidCount) {
            val newestValid = validFiles.maxByOrNull { it.createdTimeMs }
            if (newestValid != null) toDelete.remove(newestValid.id)
        } else if (reserveSlotForIncoming && totalValidCount == 1) {
            // Only 1 existing valid backup and new one isn't verified yet -> do not delete it!
            toDelete.clear()
        }

        if (quotaLimitBytes <= 0L) {
            return RetentionPlan(toDelete.values.toList(), insufficientStorage = false)
        }

        val reclaimedByTier = toDelete.values.sumOf { it.sizeBytes }
        var effectiveFree = (quotaLimitBytes - quotaUsedBytes) + reclaimedByTier

        if (effectiveFree < incomingSizeBytes) {
            // Proactively prune oldest non-protected backups if space is needed, leaving at least 1 valid backup
            val remaining = validFiles
                .filter { it.id !in toDelete && !isProtected(it) }
                .sortedWith(
                    compareBy<DriveFileItem> {
                        when (it.tier.uppercase()) {
                            "MANUAL" -> 0
                            "DAILY" -> 1
                            "WEEKLY" -> 2
                            "MONTHLY" -> 3
                            else -> 0
                        }
                    }.thenBy { it.createdTimeMs }
                )

            for (candidate in remaining) {
                if (effectiveFree >= incomingSizeBytes) break
                val remainingValidAfterDelete = totalValidCount - toDelete.size - 1
                if (remainingValidAfterDelete < 1) break
                toDelete[candidate.id] = candidate
                effectiveFree += candidate.sizeBytes
            }
        }

        val insufficient = effectiveFree < incomingSizeBytes
        return RetentionPlan(
            filesToDelete = toDelete.values.toList(),
            insufficientStorage = insufficient
        )
    }
}
