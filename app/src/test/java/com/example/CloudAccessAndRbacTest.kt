package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.models.AppPermission
import com.example.domain.models.UserRole
import com.example.sync.firebase.DeviceRegistrationCloud
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.sync.firebase.ShopAccessInviteCloud
import com.example.sync.firebase.ShopCloudAccessRepository
import com.example.sync.firebase.ShopProfileIndexCloud
import com.example.sync.firebase.StaffUidAclCloud
import com.example.utils.BackupHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudAccessAndRbacTest {

    private lateinit var context: Context
    private lateinit var accessRepo: ShopCloudAccessRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        accessRepo = ShopCloudAccessRepository(FirebaseSyncRepository(context))
    }

    @Test
    fun `role permission defaults and serialization strictly isolate admin, manager, and sales staff`() {
        val adminPerms = AppPermission.defaultForRole(UserRole.ADMINISTRATOR)
        assertEquals(AppPermission.entries.toSet(), adminPerms)

        val managerPerms = AppPermission.defaultForRole(UserRole.MANAGER)
        assertTrue(AppPermission.MANAGE_PRODUCTS in managerPerms)
        assertTrue(AppPermission.VIEW_PROFIT in managerPerms)
        assertTrue(AppPermission.VIEW_REPORTS in managerPerms)
        assertFalse(AppPermission.MANAGE_USERS in managerPerms)
        assertFalse(AppPermission.BACKUP_RESTORE in managerPerms)

        val salesPerms = AppPermission.defaultForRole(UserRole.SALES_STAFF)
        assertTrue(AppPermission.CREATE_SALES in salesPerms)
        assertTrue(AppPermission.VIEW_PRODUCTS in salesPerms)
        assertTrue(AppPermission.MANAGE_CUSTOMERS in salesPerms)
        assertFalse(AppPermission.VIEW_PROFIT in salesPerms)
        assertFalse(AppPermission.MANAGE_USERS in salesPerms)
        assertFalse(AppPermission.CHANGE_SETTINGS in salesPerms)

        val serialized = AppPermission.serialize(salesPerms)
        val roundTrip = AppPermission.deserialize(serialized, UserRole.SALES_STAFF)
        assertEquals(salesPerms, roundTrip)

        // Blank / corrupt permissions safely fall back to role default
        assertEquals(salesPerms, AppPermission.deserialize("", UserRole.SALES_STAFF))
        assertEquals(managerPerms, AppPermission.deserialize("INVALID_TOKEN", UserRole.MANAGER))
    }

    @Test
    fun `shopCodeForOwner and computeAccessDocId produce deterministic cross-platform identifiers`() {
        assertEquals("ALICE123", accessRepo.shopCodeForOwner("alice-123_xyz"))
        assertEquals("UIDXXXXX", accessRepo.shopCodeForOwner("uid"))

        val id1 = accessRepo.computeAccessDocId("ownerUid1", "Rahim.Manager@GMAIL.com ")
        val id2 = accessRepo.computeAccessDocId("ownerUid1", "rahim.manager@gmail.com")
        assertEquals(id1, id2)

        val expectedHash = BackupHelper.sha256Hex("rahim.manager@gmail.com".toByteArray(Charsets.UTF_8)).take(24)
        assertEquals("ownerUid1__$expectedHash", id1)
    }

    @Test
    fun `cloud access models emit valid field maps matching firestore rules without id leaks`() {
        val profileMap = ShopProfileIndexCloud(
            id = "owner1",
            ownerUid = "owner1",
            ownerEmail = "Owner@Gmail.com",
            ownerEmailLower = "owner@gmail.com",
            shopCode = "OWNER1XX",
            shopName = "MR Shop"
        ).toCreateMap()
        assertFalse(profileMap.containsKey("id"))
        assertEquals("OWNER1XX", profileMap["shopCode"])

        val inviteMap = ShopAccessInviteCloud(
            id = "doc1",
            ownerUid = "owner1",
            ownerEmail = "owner@gmail.com",
            shopName = "MR Shop",
            staffEmail = "karim@gmail.com",
            staffUid = "karimUid",
            staffName = "Karim",
            role = "SALES_STAFF",
            permissions = "VIEW_PRODUCTS,CREATE_SALES",
            status = "PENDING",
            requestedDeviceId = "Android_1",
            requestedDeviceName = "Pixel 8",
            requestedPlatform = "ANDROID"
        ).toCreateMap()
        assertFalse(inviteMap.containsKey("id"))
        assertEquals("PENDING", inviteMap["status"])
        assertEquals("ANDROID", inviteMap["requestedPlatform"])

        val aclMap = StaffUidAclCloud(
            id = "karimUid",
            ownerUid = "owner1",
            staffUid = "karimUid",
            staffEmail = "karim@gmail.com",
            staffName = "Karim",
            accessDocId = "doc1",
            role = "SALES_STAFF",
            permissions = "VIEW_PRODUCTS,CREATE_SALES",
            status = "ACTIVE"
        ).toCreateMap()
        assertFalse(aclMap.containsKey("id"))
        assertEquals("doc1", aclMap["accessDocId"])

        val deviceMap = DeviceRegistrationCloud(
            id = "Android_1",
            ownerUid = "owner1",
            deviceId = "Android_1",
            deviceName = "Pixel 8",
            platform = "ANDROID",
            userUid = "karimUid",
            userEmail = "karim@gmail.com",
            userName = "Karim",
            role = "SALES_STAFF",
            appVersion = "1.9.5",
            status = "ACTIVE"
        ).toCreateMap()
        assertFalse(deviceMap.containsKey("id"))
        assertEquals("1.9.5", deviceMap["appVersion"])
        assertEquals("ANDROID", deviceMap["platform"])
    }
}
