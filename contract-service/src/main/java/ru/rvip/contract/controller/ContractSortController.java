package ru.rvip.contract.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.rvip.common.error.ErrorResponse;
import ru.rvip.contract.sort.ContractSortService;
import ru.rvip.contract.sort.SeedDeleteResponse;
import ru.rvip.contract.sort.SeedResponse;
import ru.rvip.contract.sort.SortBenchmarkResponse;
import ru.rvip.contract.sort.SortDemoResponse;
import ru.rvip.contract.sort.SortedContractsResponse;

@RestController
@RequestMapping("/api/contracts")
@Tag(name = "Параллельная сортировка", description = "Сортировка договоров параллельным слиянием")
public class ContractSortController {

    private final ContractSortService contractSortService;

    public ContractSortController(ContractSortService contractSortService) {
        this.contractSortService = contractSortService;
    }

    @GetMapping("/sorted")
    @Operation(summary = "Отсортировать договоры параллельным слиянием",
            description = "Загружает подходящие договоры и сортирует их библиотекой parallel-sort. "
                    + "Время sortDurationMs включает только сортировку.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Отсортированный список"),
            @ApiResponse(responseCode = "400", description = "Некорректные параметры",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Нет токена"),
            @ApiResponse(responseCode = "403", description = "Недостаточно прав")
    })
    public SortedContractsResponse sorted(
            @Parameter(description = "Поле сортировки", example = "openedAt")
            @RequestParam(defaultValue = "id") String sortBy,
            @Parameter(description = "Порядок", example = "asc")
            @RequestParam(defaultValue = "asc") String order,
            @Parameter(description = "Число потоков, 1..64", example = "4")
            @RequestParam(required = false) Integer threads,
            @Parameter(description = "Сколько первых элементов вернуть, 1..5000", example = "100")
            @RequestParam(required = false) Integer limit,
            @Parameter(description = "Фильтр статуса", example = "ACTIVE")
            @RequestParam(required = false) String status,
            @Parameter(description = "Вернуть шаги алгоритма, если записей не больше 100", example = "false")
            @RequestParam(defaultValue = "false") boolean trace) {
        return contractSortService.sorted(sortBy, order, threads, limit, status, trace);
    }

    @GetMapping("/sorted/demo")
    @Operation(summary = "Демонстрация алгоритма на переданных числах",
            description = "Пример из задания: ids=3,2,6,9,2,3,5,8,2,1,11 и threads=5.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Раунды и итог"),
            @ApiResponse(responseCode = "400", description = "Некорректные параметры",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Нет токена"),
            @ApiResponse(responseCode = "403", description = "Недостаточно прав")
    })
    public SortDemoResponse demo(
            @Parameter(description = "Числа через запятую", example = "3,2,6,9,2,3,5,8,2,1,11")
            @RequestParam String ids,
            @Parameter(description = "Первоначальное число потоков", example = "5")
            @RequestParam(defaultValue = "5") int threads) {
        return contractSortService.demo(ids, threads);
    }

    @GetMapping("/sorted/benchmark")
    @Operation(summary = "Сравнить время сортировки на разном числе потоков",
            description = "Данные загружаются один раз, затем 2 прогрева и repeat замеров на каждое значение threads.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Замеры"),
            @ApiResponse(responseCode = "400", description = "Некорректные параметры",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Нет токена"),
            @ApiResponse(responseCode = "403", description = "Недостаточно прав")
    })
    public SortBenchmarkResponse benchmark(
            @Parameter(description = "Список потоков через запятую, до 10 значений", example = "1,2,4,8,16")
            @RequestParam String threads,
            @Parameter(description = "Число замеров, 1..20", example = "5")
            @RequestParam(defaultValue = "5") int repeat,
            @Parameter(description = "Поле сортировки", example = "openedAt")
            @RequestParam(defaultValue = "openedAt") String sortBy,
            @Parameter(description = "Порядок", example = "asc")
            @RequestParam(defaultValue = "asc") String order) {
        return contractSortService.benchmark(threads, repeat, sortBy, order);
    }

    @PostMapping("/seed")
    @Operation(summary = "Сгенерировать тестовые договоры",
            description = "Только ADMIN. Номера GEN-000001 и дальше, существующие записи не затираются.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Записи добавлены"),
            @ApiResponse(responseCode = "400", description = "Некорректный count",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Нет токена"),
            @ApiResponse(responseCode = "403", description = "Нужна роль ADMIN")
    })
    public SeedResponse seed(
            @Parameter(description = "Сколько договоров добавить, 1..1000000", example = "200000")
            @RequestParam int count) {
        return contractSortService.seed(count);
    }

    @DeleteMapping("/seed")
    @Operation(summary = "Удалить сгенерированные договоры",
            description = "Только ADMIN. Удаляет записи с номером GEN-%.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Записи удалены"),
            @ApiResponse(responseCode = "401", description = "Нет токена"),
            @ApiResponse(responseCode = "403", description = "Нужна роль ADMIN")
    })
    public SeedDeleteResponse deleteSeed() {
        return contractSortService.deleteSeed();
    }
}
