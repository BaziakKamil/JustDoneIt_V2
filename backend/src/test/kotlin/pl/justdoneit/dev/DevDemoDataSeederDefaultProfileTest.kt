package pl.justdoneit.dev

import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Autowired
import pl.justdoneit.IntegrationTestBase

class DevDemoDataSeederDefaultProfileTest : IntegrationTestBase() {

    @Autowired
    private lateinit var seederProvider: ObjectProvider<DevDemoDataSeeder>

    @Test
    fun `seeder bean is not loaded outside dev profile`() {
        assertNull(seederProvider.ifAvailable)
    }
}
