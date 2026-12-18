package it.vercruysse.lemmyapi.v0

import it.vercruysse.lemmyapi.datatypes.FederatedInstanceView
import it.vercruysse.lemmyapi.datatypes.FederationAllowList
import it.vercruysse.lemmyapi.datatypes.FederationBlockList
import it.vercruysse.lemmyapi.datatypes.FederationQueueState
import it.vercruysse.lemmyapi.datatypes.GetFederatedInstances
import it.vercruysse.lemmyapi.datatypes.Instance
import it.vercruysse.lemmyapi.datatypes.PagedResponse
import it.vercruysse.lemmyapi.enums.GetFederatedInstancesKind
import it.vercruysse.lemmyapi.utils.LegacyPaging

/**
 * Pre 1.0 Lemmy returns all federated instances at once, as linked, allowed and blocked lists.
 * This filters them like the 1.0 endpoint and pages them client side.
 *
 * The allow and block list entries have no dates of their own pre 1.0, so they use the instance's dates.
 */
internal object LegacyFederatedInstances {
    class Entry(val instance: Instance, val queueState: FederationQueueState? = null)

    fun page(
        form: GetFederatedInstances,
        page: Long,
        linked: List<Entry>,
        allowed: List<Entry>,
        blocked: List<Entry>,
    ): PagedResponse<FederatedInstanceView> {
        val allowedIds = allowed.map { it.instance.id }.toSet()
        val blockedIds = blocked.map { it.instance.id }.toSet()
        val selected = when (form.kind) {
            GetFederatedInstancesKind.All -> (linked + allowed + blocked).distinctBy { it.instance.id }
            GetFederatedInstancesKind.Linked -> linked
            GetFederatedInstancesKind.Allowed -> allowed
            GetFederatedInstancesKind.Blocked -> blocked
        }
        val views = selected
            .filter { form.domain_filter == null || fuzzyMatches(it.instance.domain, form.domain_filter) }
            .map { entry ->
                val instance = entry.instance
                FederatedInstanceView(
                    instance = instance,
                    queue_state = entry.queueState,
                    blocked = if (instance.id in blockedIds) FederationBlockList(instance.published_at, instance.updated_at) else null,
                    allowed = if (instance.id in allowedIds) FederationAllowList(instance.published_at, instance.updated_at) else null,
                )
            }
        return LegacyPaging.slice(views, page, form.limit)
    }

    /**
     * Mirrors Lemmy 1.0's `ILIKE fuzzy_search(filter)`: case insensitive, every space is a wildcard,
     * so the space separated parts must occur in order. Other characters match literally.
     */
    internal fun fuzzyMatches(value: String, filter: String): Boolean {
        var from = 0
        for (part in filter.split(' ')) {
            val index = value.indexOf(part, from, ignoreCase = true)
            if (index < 0) return false
            from = index + part.length
        }
        return true
    }
}
