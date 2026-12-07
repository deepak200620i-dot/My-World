package com.myworld.expressions

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberRepository
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import java.time.Clock

class ExpressionsServiceTest {

    @Test
    fun `curated stickers filter by category and keyword`() {
        val repo = mock<SharedAssetFavoriteRepository>()
        val authz = CoupleAuthorizationService(mock<CoupleMemberRepository>())
        val service = ExpressionsService(repo, authz, AppExpressionsProperties(), Clock.systemUTC())

        val hugs = service.searchStickers(category = "Hugs", query = null)
        assertTrue(hugs.isNotEmpty())
        assertTrue(hugs.all { it.category == "Hugs" })

        val bear = service.searchStickers(category = null, query = "bear")
        assertTrue(bear.any { it.id == "stk_hug_bear" })
    }
}
