package com.fridgewise.app.feature.report.data

import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.data.remote.FridgeApiService
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.feature.inventory.domain.NoAccessibleFridgesException
import com.fridgewise.app.feature.report.domain.FridgeReport
import com.fridgewise.app.feature.report.domain.ReportPeriod
import com.fridgewise.app.feature.report.domain.ReportRepository
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseReportRepository
    @Inject
    constructor(
        private val clientProvider: SupabaseClientProvider,
        private val api: FridgeApiService,
        private val loadWorkspace: LoadFridgeWorkspaceUseCase,
    ) : ReportRepository {
        override suspend fun loadReport(period: ReportPeriod): FridgeReport =
            safely {
                val workspace = loadWorkspace().getOrElse { throw it }
                if (workspace.fridges.isEmpty()) throw NoAccessibleFridgesException()
                val fridgeId = workspace.activeFridgeId ?: throw FridgeError.NotFound("Bạn chưa có tủ đang dùng.")
                val fridge =
                    workspace.fridges.firstOrNull { it.id == fridgeId }
                        ?: throw FridgeError.Forbidden("Tủ đang chọn không còn quyền truy cập.")

                val zone =
                    runCatching { ZoneId.of(api.getSettings().data.timezone) }
                        .getOrDefault(DEFAULT_ZONE)
                val now = Instant.now()
                val today = now.atZone(zone).toLocalDate()
                val (fromTs, toTs) = periodBounds(period, today, now, zone)

                val params =
                    buildJsonObject {
                        put("p_fridge_id", fridgeId)
                        if (fromTs != null) put("p_from_ts", fromTs.toString()) else put("p_from_ts", JsonNull)
                        if (toTs != null) put("p_to_ts", toTs.toString()) else put("p_to_ts", JsonNull)
                    }

                val dto =
                    clientProvider
                        .get()
                        .postgrest
                        .rpc(GET_FRIDGE_ANALYTICS_RPC, params)
                        .decodeAs<FridgeAnalyticsDto>()

                dto.toDomain(fridge = fridge, period = period, fallbackDate = today)
            }

        private suspend fun <T> safely(block: suspend () -> T): T =
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: NoAccessibleFridgesException) {
                throw error
            } catch (error: FridgeError) {
                throw error
            } catch (error: Exception) {
                throw when {
                    error is IOException || error is HttpRequestException -> {
                        FridgeError.Network("Không thể kết nối. Kiểm tra mạng rồi thử lại.")
                    }

                    error is HttpException && error.code() == 401 -> {
                        FridgeError.Unauthorized("Phiên đăng nhập đã hết hạn. Hãy đăng nhập lại.")
                    }

                    error is HttpException && error.code() == 403 -> {
                        FridgeError.Forbidden("Bạn không còn quyền truy cập tủ này.")
                    }

                    error is RestException && error.statusCode == 401 -> {
                        FridgeError.Unauthorized("Phiên đăng nhập đã hết hạn. Hãy đăng nhập lại.")
                    }

                    error is RestException && error.statusCode == 403 -> {
                        FridgeError.Forbidden("Bạn không còn quyền truy cập tủ này.")
                    }

                    error is PostgrestRestException &&
                        (error.code == "42501" || error.error == "FORBIDDEN") -> {
                        FridgeError.Forbidden("Bạn không còn quyền truy cập tủ này.")
                    }

                    error is PostgrestRestException && error.error == "UNAUTHORIZED" -> {
                        FridgeError.Unauthorized("Phiên đăng nhập đã hết hạn. Hãy đăng nhập lại.")
                    }

                    else -> {
                        FridgeError.Unknown("Không thể tải báo cáo phân tích. Vui lòng thử lại.")
                    }
                }
            }

        companion object {
            private const val GET_FRIDGE_ANALYTICS_RPC = "get_fridge_analytics"
            private val DEFAULT_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

            internal fun periodBounds(
                period: ReportPeriod,
                today: LocalDate,
                now: Instant,
                zone: ZoneId,
            ): Pair<Instant?, Instant?> =
                when (period) {
                    ReportPeriod.WEEK -> today.minusDays(6).atStartOfDay(zone).toInstant() to now
                    ReportPeriod.MONTH -> today.minusDays(29).atStartOfDay(zone).toInstant() to now
                    ReportPeriod.QUARTER -> today.minusDays(89).atStartOfDay(zone).toInstant() to now
                    ReportPeriod.ALL -> null to null
                }
        }
    }
