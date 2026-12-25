package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.core.model.ConsentGrant
import com.jarvis.assistant.core.model.ProposedAction
import com.jarvis.assistant.core.model.RiskLevel

/**
 * Enforces time-limited consent leases and an immediate Kill Switch for
 * sensitive Android capabilities. Never bypasses mandatory L3/L4 confirmations.
 */
object ConsentPolicyEngine {
    val SENSITIVE_CAPABILITIES: Set<AndroidPermissionType> = setOf(
        AndroidPermissionType.ACCESSIBILITY_SERVICE,
        AndroidPermissionType.NOTIFICATION_LISTENER,
        AndroidPermissionType.MEDIA_PROJECTION,
    )

    const val DEFAULT_LEASE_MINUTES = 15
    const val EXTENDED_LEASE_MINUTES = 60

    fun grantLease(
        permission: AndroidPermissionType,
        durationMinutes: Int,
        nowEpochMs: Long,
    ): ConsentGrant {
        val safeMinutes = durationMinutes.coerceIn(1, 240)
        return ConsentGrant(
            permission = permission,
            grantedAtEpochMs = nowEpochMs,
            expiresAtEpochMs = nowEpochMs + safeMinutes * 60_000L,
            killedManually = false,
        )
    }

    fun revokeLease(permission: AndroidPermissionType): ConsentGrant = ConsentGrant(
        permission = permission,
        grantedAtEpochMs = null,
        expiresAtEpochMs = null,
        killedManually = true,
    )

    fun killAll(grants: Map<AndroidPermissionType, ConsentGrant>): Map<AndroidPermissionType, ConsentGrant> =
        grants.keys.associateWith { perm -> revokeLease(perm) }

    fun activePermissions(
        grants: Map<AndroidPermissionType, ConsentGrant>,
        nowEpochMs: Long,
    ): Set<AndroidPermissionType> = grants.values
        .filter { it.isActive(nowEpochMs) }
        .map { it.permission }
        .toSet()

    fun evaluateWithLease(
        action: ProposedAction,
        l2AutoConfirm: Boolean,
        memoryCaptureEnabled: Boolean,
        osGrantedPermissions: Set<AndroidPermissionType>,
        leases: Map<AndroidPermissionType, ConsentGrant>,
        nowEpochMs: Long,
    ): ActionAuthorizationDecision {
        // Sensitive device capabilities require BOTH OS grant AND active non-expired lease.
        val activeLeases = activePermissions(leases, nowEpochMs)
        val effectivePermissions = osGrantedPermissions.filter { perm ->
            perm !in SENSITIVE_CAPABILITIES || perm in activeLeases
        }.toSet()

        val base = JarvisOrchestrator.evaluateAuthorization(
            action = action,
            settings = AuthorizationSettings(
                l2AutoConfirm = l2AutoConfirm,
                memoryCaptureEnabled = memoryCaptureEnabled,
                grantedPermissions = effectivePermissions,
            ),
        )

        // Extra explicit reason when a sensitive lease expired or was killed.
        if (
            action.actionId == "ui_click" &&
            AndroidPermissionType.ACCESSIBILITY_SERVICE in osGrantedPermissions &&
            AndroidPermissionType.ACCESSIBILITY_SERVICE !in activeLeases
        ) {
            return ActionAuthorizationDecision(
                authoritativeRiskLevel = JarvisOrchestrator.getAuthoritativeRiskLevel(action),
                allowedToExecuteImmediately = false,
                requiresConfirmation = false,
                blocked = true,
                reasonFa = "مجوز موقت دسترسی Accessibility منقضی یا با Kill Switch متوقف شده است.",
                reasonEn = "Time-limited Accessibility consent expired or was stopped by Kill Switch.",
            )
        }

        // Defense-in-depth: active leases NEVER bypass mandatory L3/L4 confirmation.
        if (base.authoritativeRiskLevel == RiskLevel.L3 || base.authoritativeRiskLevel == RiskLevel.L4) {
            return base.copy(allowedToExecuteImmediately = false, requiresConfirmation = true)
        }
        return base
    }
}
