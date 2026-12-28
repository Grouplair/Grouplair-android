package org.thoughtcrime.securesms.grouplair

import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.thoughtcrime.securesms.api.server.JsonServerApi
import org.thoughtcrime.securesms.api.server.ServerApiErrorManager
import org.thoughtcrime.securesms.api.server.ServerApiExecutor
import org.thoughtcrime.securesms.api.server.ServerApiRequest
import org.thoughtcrime.securesms.api.server.execute
import javax.inject.Inject
import javax.inject.Singleton

class GrouplairSearchApi @AssistedInject constructor(
    @Assisted("query") private val query: String,
    @Assisted("category") private val categoryId: Int?,
    @Assisted("page") private val page: Int,
    json: Json,
    errorManager: ServerApiErrorManager,
) : JsonServerApi<GrouplairSearchResponse>(json, errorManager) {
    override val httpMethod: String get() = "GET"
    override val httpEndpoint: String get() = GrouplairSearchPaths.search(query, categoryId, page)
    override val responseSerializer: DeserializationStrategy<GrouplairSearchResponse> get() = GrouplairSearchResponse.serializer()
    override fun buildJsonPayload(): JsonElement? = null

    @AssistedFactory
    interface Factory {
        fun create(@Assisted("query") query: String, @Assisted("category") categoryId: Int?, @Assisted("page") page: Int): GrouplairSearchApi
    }
}

class GrouplairGroupApi @AssistedInject constructor(
    @Assisted private val code: String,
    json: Json,
    errorManager: ServerApiErrorManager,
) : JsonServerApi<GrouplairGroup>(json, errorManager) {
    override val httpMethod: String get() = "GET"
    override val httpEndpoint: String get() = GrouplairSearchPaths.group(code)
    override val responseSerializer: DeserializationStrategy<GrouplairGroup> get() = GrouplairGroup.serializer()
    override fun buildJsonPayload(): JsonElement? = null

    @AssistedFactory
    interface Factory { fun create(code: String): GrouplairGroupApi }
}

class GrouplairCategoriesApi @Inject constructor(
    json: Json,
    errorManager: ServerApiErrorManager,
) : JsonServerApi<GrouplairCategoriesResponse>(json, errorManager) {
    override val httpMethod: String get() = "GET"
    override val httpEndpoint: String get() = GrouplairSearchPaths.CATEGORIES
    override val responseSerializer: DeserializationStrategy<GrouplairCategoriesResponse> get() = GrouplairCategoriesResponse.serializer()
    override fun buildJsonPayload(): JsonElement? = null
}

/** Group search on grouplair.com through the Session onion network (no direct connection, IP stays hidden). */
@Singleton
class GrouplairSearchRepository @Inject constructor(
    private val executor: ServerApiExecutor,
    private val searchApiFactory: GrouplairSearchApi.Factory,
    private val groupApiFactory: GrouplairGroupApi.Factory,
    private val categoriesApi: javax.inject.Provider<GrouplairCategoriesApi>,
) {
    suspend fun search(query: String, categoryId: Int?, page: Int): GrouplairSearchResponse =
        executor.execute(ServerApiRequest(GrouplairSearchPaths.BASE_URL, GrouplairSearchPaths.X25519_PUBKEY,
            searchApiFactory.create(query, categoryId, page)))

    /** The listed group with this join code; throws when there is none. */
    suspend fun group(code: String): GrouplairGroup =
        executor.execute(ServerApiRequest(GrouplairSearchPaths.BASE_URL, GrouplairSearchPaths.X25519_PUBKEY, groupApiFactory.create(code)))

    suspend fun categories(): List<GrouplairCategory> =
        executor.execute(ServerApiRequest(GrouplairSearchPaths.BASE_URL, GrouplairSearchPaths.X25519_PUBKEY,
            categoriesApi.get())).categories
}
