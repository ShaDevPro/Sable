package com.dualphone.app

import com.dualphone.app.core.common.AccountKind
import com.dualphone.app.core.common.AppLanguage
import com.dualphone.app.core.common.AudioRouteKind
import com.dualphone.app.core.common.BlockAction
import com.dualphone.app.core.common.BlockMode
import com.dualphone.app.core.common.withinSilentWindow
import com.dualphone.app.core.common.CallEntry
import com.dualphone.app.core.common.CallFilter
import com.dualphone.app.core.common.CallKind
import com.dualphone.app.core.common.ContactDraft
import com.dualphone.app.core.common.ContactFilter
import com.dualphone.app.core.common.ContactSummary
import com.dualphone.app.core.common.DialAction
import com.dualphone.app.core.common.NameOrder
import com.dualphone.app.core.common.PhoneIndexEntry
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.SimChoicePlan
import com.dualphone.app.core.common.SimLine
import com.dualphone.app.core.common.SyncReason
import com.dualphone.app.core.common.T9
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.common.VCard
import com.dualphone.app.core.common.accountKindOf
import com.dualphone.app.core.common.accountPriority
import com.dualphone.app.core.common.applyCallFilter
import com.dualphone.app.core.common.applyContactView
import com.dualphone.app.core.common.blockDecision
import com.dualphone.app.core.common.callIdsInGroups
import com.dualphone.app.core.common.deduplicateAddresses
import com.dualphone.app.core.common.deduplicateEmails
import com.dualphone.app.core.common.deduplicatePhones
import com.dualphone.app.core.common.deduplicateRelations
import com.dualphone.app.core.common.deduplicateWebsites
import com.dualphone.app.core.common.dialerCapability
import com.dualphone.app.core.common.draftIsSavable
import com.dualphone.app.core.common.findDuplicatePairs
import com.dualphone.app.core.common.formatDisplayName
import com.dualphone.app.core.common.globalSearch
import com.dualphone.app.core.common.groupCalls
import com.dualphone.app.core.common.initials
import com.dualphone.app.core.common.isProximityEligibleCall
import com.dualphone.app.core.common.isBirthdayValid
import com.dualphone.app.core.common.isCallWaiting
import com.dualphone.app.core.common.shouldUseProximityScreenOff
import com.dualphone.app.core.common.isRtlLanguage
import com.dualphone.app.core.common.moveFavorite
import com.dualphone.app.core.common.orderFavorites
import com.dualphone.app.core.common.planSim
import com.dualphone.app.core.common.recordingCapability
import com.dualphone.app.core.common.reduceDialpad
import com.dualphone.app.core.common.relativeTime
import com.dualphone.app.core.common.resolveDarkTheme
import com.dualphone.app.core.common.resolveNormalAudioRoute
import com.dualphone.app.core.common.shouldUseLightPhotoOverlay
import com.dualphone.app.core.common.suggestNumbers
import com.dualphone.app.core.common.syncReason
import com.dualphone.app.core.common.toggleCallGroupSelection
import com.dualphone.app.core.common.toNightPolicy
import com.dualphone.app.core.common.NightPolicy
import com.dualphone.app.core.common.TimeBucket
import com.dualphone.app.core.common.CapabilityStatus
import com.dualphone.app.core.common.ContactDetails
import com.dualphone.app.core.common.LabeledValue
import com.dualphone.app.core.common.LiveCallState
import com.dualphone.app.core.common.PostalValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainLogicTest {
    @Test fun themeManualOverridesSystemAndIsIndependentFromLanguage() {
        assertFalse(resolveDarkTheme(ThemeMode.LIGHT, systemDark = true))
        assertTrue(resolveDarkTheme(ThemeMode.DARK, systemDark = false))
        assertTrue(resolveDarkTheme(ThemeMode.SYSTEM, systemDark = true))
        assertFalse(resolveDarkTheme(ThemeMode.SYSTEM, systemDark = false))
        assertEquals(NightPolicy.LIGHT, ThemeMode.LIGHT.toNightPolicy())
        assertEquals(NightPolicy.FOLLOW_SYSTEM, ThemeMode.SYSTEM.toNightPolicy())
        assertTrue(isRtlLanguage(AppLanguage.AR, systemRtl = false))
        assertFalse(isRtlLanguage(AppLanguage.FR, systemRtl = true))
        assertTrue(isRtlLanguage(AppLanguage.SYSTEM, systemRtl = true))
        assertEquals(ThemeMode.DARK, com.dualphone.app.core.common.decodeTheme("DARK"))
        assertEquals(AppLanguage.SYSTEM, com.dualphone.app.core.common.decodeLanguage("nope"))
    }

    @Test fun dialpadReducerBackspaceClearPasteAndPlus() {
        assertEquals("06", reduceDialpad("", DialAction.Key("0")).let { reduceDialpad(it, DialAction.Key("6")) })
        assertEquals("0", reduceDialpad("06", DialAction.Backspace))
        assertEquals("", reduceDialpad("06", DialAction.Clear))
        assertEquals("+3361", reduceDialpad("", DialAction.Paste(" +33 6-1 ")))
        assertEquals("+", reduceDialpad("", DialAction.LongZero("")))
        assertEquals("10", reduceDialpad("1", DialAction.LongZero("1")))
    }

    @Test fun internationalAndEmergencyNumbers() {
        val split = PhoneNumbers.splitInternational("+33612345678")
        assertEquals("33", split?.callingCode)
        assertEquals("FR", split?.regionIso)
        assertEquals("612345678", split?.national)
        assertEquals("33612345678", PhoneNumbers.key("0033612345678"))
        assertTrue(PhoneNumbers.equivalent("+33 6 12 34 56 78", "0612345678"))
        assertTrue(PhoneNumbers.isEmergency("112"))
        assertTrue(PhoneNumbers.isEmergency("15"))
        assertFalse(PhoneNumbers.isEmergency("+33612345678"))
        assertNull(PhoneNumbers.splitInternational("0612345678"))
    }

    @Test fun t9AndSuggestions() {
        assertTrue(T9.nameMatches("Jon", "566"))
        assertFalse(T9.nameMatches("Ada", "566"))
        val index = listOf(
            PhoneIndexEntry(1, "Ada Lovelace", "+33102030405", "33102030405", null, ""),
            PhoneIndexEntry(2, "Jon", "0600000000", "0600000000", null, ""),
        )
        assertEquals(1, suggestNumbers("566", index).size)
        assertEquals("Jon", suggestNumbers("566", index).first().name)
        assertEquals("Ada Lovelace", suggestNumbers("3310203", index).first().name)
    }

    @Test fun contactSearchSortAndFilters() {
        val now = 1_700_000_000_000L
        val contacts = listOf(
            summary(1, "Jean Martin", "Jean", "Martin", "+331", true, now),
            summary(2, "", "", "", null, false, now - 20L * 86_400_000),
            summary(3, "Studio", "Studio", "", null, false, now, org = "Atelier"),
        )
        val phones = listOf(PhoneIndexEntry(1, "Jean Martin", "+331", "331", null, ""))
        val byFamily = applyContactView(contacts, "", ContactFilter.ALL, true, NameOrder.FAMILY_FIRST, "fr", now, phones)
        assertEquals("Martin", byFamily.first().familyName)
        val favorites = applyContactView(contacts, "", ContactFilter.FAVORITES, false, NameOrder.GIVEN_FIRST, "en", now, phones)
        assertEquals(listOf(1L), favorites.map { it.id })
        val noName = applyContactView(contacts, "", ContactFilter.NO_NAME, false, NameOrder.GIVEN_FIRST, "en", now, phones)
        assertEquals(listOf(2L), noName.map { it.id })
        val search = applyContactView(contacts, "atelier", ContactFilter.ALL, false, NameOrder.GIVEN_FIRST, "en", now, phones)
        assertEquals(listOf(3L), search.map { it.id })
        assertEquals("Martin, Jean", formatDisplayName("Jean", "", "Martin", "", NameOrder.FAMILY_FIRST))
        assertEquals("JM", initials("Jean Martin"))
    }

    @Test fun callGroupingFilterAndGlobalSearch() {
        val a = call(1, "+33611111111", "Ada", CallKind.MISSED, 300)
        val b = call(2, "0611111111", "Ada", CallKind.OUTGOING, 200)
        val c = call(3, "", null, CallKind.INCOMING, 100, restricted = true)
        val d = call(4, "", null, CallKind.INCOMING, 50, restricted = true)
        val groups = groupCalls(listOf(a, b, c, d))
        assertEquals(3, groups.size)
        assertEquals(2, groups.first { it.name == "Ada" }.count)
        val missed = applyCallFilter(groups, CallFilter.MISSED, "")
        assertEquals(1, missed.size)
        val contacts = listOf(summary(1, "Ada", "Ada", "", "+33611111111", true, 10))
        val found = globalSearch("ada", contacts, listOf(a, b), contacts, emptyList())
        assertEquals(1, found.first.size)
        assertEquals(2, found.second.size)
        assertEquals(1, found.third.size)
    }

    @Test fun callHistoryGroupsAndFilteredResultsStayNewestFirst() {
        val entries = listOf(
            call(1, "0611111111", "Ada", CallKind.INCOMING, 100),
            call(2, "0611111111", "Ada", CallKind.OUTGOING, 400),
            call(3, "0622222222", "Bob", CallKind.INCOMING, 300),
            call(4, "0622222222", "Bob", CallKind.INCOMING, 300),
        )

        val groups = groupCalls(entries)
        assertEquals(listOf(400L, 300L), groups.map { it.latest.dateMillis })
        assertEquals(listOf(400L, 100L), groups.first().entries.map { it.dateMillis })
        assertEquals(4L, groups.last().latest.id)

        val incoming = applyCallFilter(groups, CallFilter.INCOMING, "")
        assertEquals(listOf(300L, 100L), incoming.map { it.latest.dateMillis })
    }

    @Test fun missedCallBadgeCountsOnlyNewMissedEntries() {
        val group = groupCalls(
            listOf(
                call(1, "0611111111", "Ada", CallKind.MISSED, 300).copy(isNew = true),
                call(2, "0611111111", "Ada", CallKind.MISSED, 200),
                call(3, "0611111111", "Ada", CallKind.OUTGOING, 100).copy(isNew = true),
            ),
        ).single()

        assertEquals(1, group.newMissedCount)
    }

    @Test fun callWaitingRequiresRingingCallAndAnotherActiveOrHeldCall() {
        assertTrue(isCallWaiting(LiveCallState.RINGING, listOf(LiveCallState.ACTIVE)))
        assertTrue(isCallWaiting(LiveCallState.RINGING, listOf(LiveCallState.HOLDING)))
        assertFalse(isCallWaiting(LiveCallState.RINGING, listOf(LiveCallState.DISCONNECTED)))
        assertFalse(isCallWaiting(LiveCallState.ACTIVE, listOf(LiveCallState.RINGING)))
    }

    @Test fun proximityScreenOffRequiresAnActiveCallOnTheEarpiece() {
        assertTrue(shouldUseProximityScreenOff(true, AudioRouteKind.EARPIECE))
        assertFalse(shouldUseProximityScreenOff(false, AudioRouteKind.EARPIECE))
        assertFalse(shouldUseProximityScreenOff(true, AudioRouteKind.SPEAKER))
        assertFalse(shouldUseProximityScreenOff(true, AudioRouteKind.BLUETOOTH))
        assertFalse(shouldUseProximityScreenOff(true, AudioRouteKind.WIRED_HEADSET))
    }

    @Test fun toggleSpeakerReturnsToPreviousOrAvailableNormalRoute() {
        assertEquals(
            AudioRouteKind.EARPIECE,
            resolveNormalAudioRoute(AudioRouteKind.EARPIECE, setOf(AudioRouteKind.EARPIECE, AudioRouteKind.SPEAKER)),
        )
        assertEquals(
            AudioRouteKind.WIRED_HEADSET,
            resolveNormalAudioRoute(AudioRouteKind.EARPIECE, setOf(AudioRouteKind.WIRED_HEADSET, AudioRouteKind.SPEAKER)),
        )
        assertEquals(
            AudioRouteKind.BLUETOOTH,
            resolveNormalAudioRoute(AudioRouteKind.BLUETOOTH, setOf(AudioRouteKind.EARPIECE, AudioRouteKind.BLUETOOTH, AudioRouteKind.SPEAKER)),
        )
        assertEquals(
            AudioRouteKind.EARPIECE,
            resolveNormalAudioRoute(AudioRouteKind.SPEAKER, setOf(AudioRouteKind.EARPIECE, AudioRouteKind.SPEAKER)),
        )
    }

    @Test fun proximitySensorIsEnabledWhileAnAudioCallIsDialingOrConnected() {
        assertTrue(isProximityEligibleCall(LiveCallState.DIALING, false))
        assertTrue(isProximityEligibleCall(LiveCallState.CONNECTING, false))
        assertTrue(isProximityEligibleCall(LiveCallState.ACTIVE, false))
        assertFalse(isProximityEligibleCall(LiveCallState.RINGING, false))
        assertFalse(isProximityEligibleCall(LiveCallState.HOLDING, false))
        assertFalse(isProximityEligibleCall(LiveCallState.ACTIVE, true))
    }

    @Test fun callGroupSelectionTogglesAllEntriesAndSelectsAllVisibleGroups() {
        val groups = groupCalls(
            listOf(
                call(1, "0611111111", "Ada", CallKind.MISSED, 300),
                call(2, "+33611111111", "Ada", CallKind.OUTGOING, 200),
                call(3, "0622222222", "Grace", CallKind.INCOMING, 100),
            ),
        )
        val ada = groups.first { it.name == "Ada" }
        val selected = toggleCallGroupSelection(emptySet(), ada)
        assertEquals(setOf(1L, 2L), selected)
        assertEquals(emptySet<Long>(), toggleCallGroupSelection(selected, ada))
        assertEquals(setOf(1L, 2L, 3L), callIdsInGroups(groups))
    }

    @Test fun duplicatesFavoritesAndSimPlan() {
        val contacts = listOf(
            summary(1, "Ada", "Ada", "Lovelace", "0611111111", false, 1),
            summary(2, "Ada", "Ada", "Lovelace", "+33611111111", false, 1),
            summary(3, "No Phone", "No", "Phone", null, false, 1),
            summary(4, "No Phone", "No", "Phone", null, false, 1),
        )
        val phones = mapOf(1L to listOf("0611111111"), 2L to listOf("+33611111111"))
        val hits = findDuplicatePairs(contacts, phones)
        assertTrue(hits.any { it.reason == "phone" })
        assertTrue(hits.any { it.reason == "name" })
        val ordered = orderFavorites(
            listOf(contacts[0].copy(starred = true), contacts[2].copy(starred = true, id = 9, displayName = "Zoe")),
            mapOf(9L to 0),
        )
        assertEquals(9L, ordered.first().id)
        val moved = moveFavorite(mapOf(1L to 0, 2L to 1), listOf(1, 2), 2, up = true)
        assertEquals(0, moved[2])
        val sim1 = SimLine(1, 0, "Orange", null, "SIM1", true)
        val sim2 = SimLine(2, 1, "Free", null, "SIM2", false)
        val sim2on = sim2.copy(active = true)
        assertTrue(planSim(listOf(sim1), null, null) is SimChoicePlan.Use)
        assertEquals(SimChoicePlan.Ask, planSim(listOf(sim1, sim2on), null, null))
        assertEquals(SimChoicePlan.Use(2), planSim(listOf(sim1, sim2on), 1, 2))
        assertEquals(SimChoicePlan.PreferredUnavailable, planSim(listOf(sim1), 2, null))
        assertEquals(SimChoicePlan.DeviceDefault, planSim(emptyList(), null, null))
        assertEquals(SimChoicePlan.Use(1), planSim(listOf(sim1, sim2), null, null))
    }

    @Test fun mmiCodesRunDirectlyWithoutSimPicker() {
        assertTrue(PhoneNumbers.isMmiCode("*#06#"))
        assertTrue(PhoneNumbers.isMmiCode("*123#"))
        assertTrue(PhoneNumbers.isMmiCode("##002#"))
        assertTrue(PhoneNumbers.isMmiCode("*#*#4636#*#*"))
        assertTrue(PhoneNumbers.isMmiCode(" *#06# "))
        assertFalse(PhoneNumbers.isMmiCode("+33612345678"))
        assertFalse(PhoneNumbers.isMmiCode("911"))
        assertFalse(PhoneNumbers.isMmiCode("*"))
        assertFalse(PhoneNumbers.isMmiCode("#"))
        assertFalse(PhoneNumbers.isMmiCode(""))
        assertFalse(PhoneNumbers.isMmiCode(null))
    }

    @Test fun blockingNeverTouchesEmergencyAndNeedsScreening() {
        assertEquals(
            BlockAction.SKIP_EMERGENCY,
            blockDecision(number = "112", inContacts = false, blocked = setOf("112"), screeningActive = true),
        )
        assertEquals(
            BlockAction.NOT_ENFORCED,
            blockDecision(number = "0611111111", inContacts = false, blocked = setOf("0611111111"), screeningActive = false),
        )
        assertEquals(
            BlockAction.BLOCK,
            blockDecision(number = "0611111111", inContacts = false, blocked = setOf("+33611111111"), screeningActive = true),
        )
        assertEquals(
            BlockAction.BLOCK,
            blockDecision(
                number = "0699999999", inContacts = false, blocked = emptySet(),
                screeningActive = true, mode = BlockMode.BLOCK_UNKNOWN,
            ),
        )
        assertEquals(
            BlockAction.ALLOW,
            blockDecision(
                number = "0699999999", inContacts = true, blocked = emptySet(),
                screeningActive = true, mode = BlockMode.BLOCK_UNKNOWN,
            ),
        )
        assertEquals(
            BlockAction.ALLOW,
            blockDecision(
                number = null, inContacts = false, blocked = emptySet(),
                screeningActive = true, mode = BlockMode.BLOCK_UNKNOWN,
            ),
        )
    }

    @Test fun whitelistBlacklistPriorityAndSilentWindow() {
        assertEquals(
            BlockAction.BLOCK,
            blockDecision(
                number = "0611111111", inContacts = true, blocked = emptySet(),
                screeningActive = true, mode = BlockMode.WHITELIST,
            ),
        )
        assertEquals(
            BlockAction.ALLOW,
            blockDecision(
                number = "0611111111", inContacts = false, blocked = emptySet(), screeningActive = true,
                allowed = setOf("+33611111111"), mode = BlockMode.WHITELIST,
            ),
        )
        // La liste noire prime sur la liste blanche.
        assertEquals(
            BlockAction.BLOCK,
            blockDecision(
                number = "0611111111", inContacts = true, blocked = setOf("+33611111111"), screeningActive = true,
                allowed = setOf("0611111111"), mode = BlockMode.WHITELIST,
            ),
        )
        // Hors plage horaire : tout passe, même en politique stricte.
        assertEquals(
            BlockAction.ALLOW,
            blockDecision(
                number = "0699999999", inContacts = false, blocked = emptySet(), screeningActive = true,
                mode = BlockMode.BLOCK_UNKNOWN, silentStartMin = 22 * 60, silentEndMin = 7 * 60, nowMin = 12 * 60,
            ),
        )
        // Dans la plage (traversée de minuit) : la politique s'applique.
        assertEquals(
            BlockAction.BLOCK,
            blockDecision(
                number = "0699999999", inContacts = false, blocked = emptySet(), screeningActive = true,
                mode = BlockMode.BLOCK_UNKNOWN, silentStartMin = 22 * 60, silentEndMin = 7 * 60, nowMin = 23 * 60,
            ),
        )
        assertTrue(withinSilentWindow(23 * 60, 22 * 60, 7 * 60))
        assertTrue(withinSilentWindow(6 * 60, 22 * 60, 7 * 60))
        assertFalse(withinSilentWindow(12 * 60, 22 * 60, 7 * 60))
        assertFalse(withinSilentWindow(600, 600, 600))
    }

    @Test fun adaptivePhotoOverlayContrastFollowsLuminance() {
        assertFalse(shouldUseLightPhotoOverlay(topLuminance = 0.12f, overallLuminance = 0.18f))
        assertFalse(shouldUseLightPhotoOverlay(topLuminance = 0.40f, overallLuminance = 0.50f))
        assertTrue(shouldUseLightPhotoOverlay(topLuminance = 0.85f, overallLuminance = 0.40f))
        assertTrue(shouldUseLightPhotoOverlay(topLuminance = 0.72f, overallLuminance = 0.75f))
    }

    @Test fun capabilitiesAndAccounts() {
        assertEquals(CapabilityStatus.SYSTEM_RESTRICTED, dialerCapability(false))
        assertEquals(CapabilityStatus.AVAILABLE, dialerCapability(true))
        assertEquals(CapabilityStatus.UNAVAILABLE, recordingCapability())
        assertEquals(SyncReason.NO_ACCOUNT, syncReason(false, true, true))
        assertEquals(SyncReason.SYNC_OFF, syncReason(true, false, true))
        assertEquals(SyncReason.OK, syncReason(true, true, true))
        assertEquals(AccountKind.GOOGLE, accountKindOf("com.google"))
        assertEquals(AccountKind.SIM, accountKindOf("vnd.sec.contact.sim"))
        assertEquals(AccountKind.PHONE, accountKindOf(null))
        assertTrue(accountPriority("com.google") < accountPriority("com.whatsapp"))
    }

    @Test fun deduplicatesLinkedContactFieldsPreservingPrimaryAndDistinctValues() {
        val phones = deduplicatePhones(
            listOf(
                LabeledValue("0770581676", 7),
                LabeledValue("+33 7 70 58 16 76", 2, primary = true),
                LabeledValue("0033770581676", 2),
                LabeledValue("+33 (0)7 70 58 16 76", 2),
                LabeledValue("0611223344", 3),
                LabeledValue("", 2),
            ),
        )
        assertEquals(2, phones.size)
        assertEquals("+33 7 70 58 16 76", phones[0].value)
        assertTrue(phones[0].primary)
        assertEquals("0611223344", phones[1].value)

        val emails = deduplicateEmails(
            listOf(
                LabeledValue("Alice@Example.com", 1),
                LabeledValue("alice@example.com", 2, primary = true),
            ),
        )
        assertEquals(1, emails.size)
        assertTrue(emails[0].primary)

        assertEquals(1, deduplicateWebsites(listOf("https://a.fr ", "HTTPS://A.FR")).size)
        assertEquals(1, deduplicateRelations(listOf(LabeledValue("Karim", 1), LabeledValue("karim", 1))).size)
        assertEquals(
            1,
            deduplicateAddresses(
                listOf(
                    PostalValue("12 Rue de Paris", street = "12  Rue de Paris", city = "Paris"),
                    PostalValue("12  rue de paris", street = "12 Rue de Paris", city = "paris"),
                ),
            ).size,
        )
    }

    @Test fun vcardRoundTripAndDraftRules() {
        assertFalse(draftIsSavable(ContactDraft()))
        assertTrue(draftIsSavable(ContactDraft(phones = listOf(com.dualphone.app.core.common.PhoneField("0610000000")))))
        assertTrue(isBirthdayValid(""))
        assertTrue(isBirthdayValid("1990-01-31"))
        assertFalse(isBirthdayValid("1990/01/31"))
        val details = ContactDetails(
            summary = summary(1, "Jean Martin", "Jean", "Martin", "+33601020304", false, 1),
            rawContactId = 9,
            middleName = "",
            prefix = "",
            suffix = "",
            nickname = "JM",
            jobTitle = "Lead",
            phones = listOf(LabeledValue("+33601020304", 2, primary = true)),
            emails = listOf(LabeledValue("jean@example.com", 1)),
            addresses = emptyList(),
            websites = listOf("https://example.com"),
            notes = "note",
            birthday = "1990-01-02",
            relations = emptyList(),
            groupIds = emptyList(),
            account = null,
        )
        val parsed = VCard.parse(VCard.write(details))
        assertEquals(1, parsed.size)
        assertEquals("Jean", parsed[0].givenName)
        assertEquals("Martin", parsed[0].familyName)
        assertEquals("+33601020304", parsed[0].phones.first().number)
        assertEquals("jean@example.com", parsed[0].emails.first().value)
        assertEquals("1990-01-02", parsed[0].birthday)
    }

    @Test fun relativeTimeBuckets() {
        val now = 10_000_000L
        assertEquals(TimeBucket.JUST_NOW, relativeTime(now, now - 10_000).bucket)
        assertEquals(TimeBucket.MINUTES, relativeTime(now, now - 120_000).bucket)
        assertEquals(TimeBucket.HOURS, relativeTime(now, now - 3_700_000).bucket)
        assertEquals(TimeBucket.DAYS, relativeTime(now, now - 2 * 86_400_000).bucket)
        assertEquals(TimeBucket.DATE, relativeTime(now, now - 10 * 86_400_000).bucket)
    }

    private fun summary(
        id: Long,
        display: String,
        given: String,
        family: String,
        phone: String?,
        starred: Boolean,
        updated: Long,
        org: String = "",
    ) = ContactSummary(id, "lk$id", display, given, family, org, null, starred, phone, phone != null, AccountKind.PHONE, null, false, updated)

    private fun call(id: Long, number: String, name: String?, kind: CallKind, date: Long, restricted: Boolean = false) =
        CallEntry(id, number, PhoneNumbers.normalize(number), restricted, name, null, kind, date, 12, null, null)
}
