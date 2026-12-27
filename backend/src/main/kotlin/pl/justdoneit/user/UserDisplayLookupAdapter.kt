package pl.justdoneit.user

import org.springframework.stereotype.Component
import pl.justdoneit.shared.UserDisplayInfo
import pl.justdoneit.shared.UserDisplayLookup
import java.util.UUID

@Component
class UserDisplayLookupAdapter(
    private val userRepository: UserRepository
) : UserDisplayLookup {
    override fun findByIds(userIds: Collection<UUID>): Map<UUID, UserDisplayInfo> {
        val uniqueIds = userIds.distinct()
        if (uniqueIds.isEmpty()) return emptyMap()
        return userRepository.findDisplayInfosByIdIn(uniqueIds).associateBy { it.id }
    }
}
