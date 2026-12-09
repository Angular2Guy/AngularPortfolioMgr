/**
 *    Copyright 2018 Sven Loesekann
   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at
       http://www.apache.org/licenses/LICENSE-2.0
   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
 */
package ch.xxx.manager.stocks;

import ch.xxx.manager.common.utils.DataHelper.CurrencyKey;
import ch.xxx.manager.common.utils.ServiceUtils;
import ch.xxx.manager.stocks.PortfolioStatisticService.CalcValuesDay;
import ch.xxx.manager.stocks.PortfolioStatisticService.LinearRegressionResults;
import ch.xxx.manager.stocks.entity.Currency;
import ch.xxx.manager.stocks.entity.DailyQuote;
import ch.xxx.manager.stocks.entity.Portfolio;
import ch.xxx.manager.stocks.entity.PortfolioElement;
import ch.xxx.manager.stocks.entity.PortfolioToSymbol;
import ch.xxx.manager.stocks.entity.Symbol;
import ch.xxx.manager.stocks.entity.Symbol.QuoteSource;
import ch.xxx.manager.stocks.entity.dto.PortfolioWithElements;
import ch.xxx.manager.stocks.repository.JpaDailyQuoteRepository;
import ch.xxx.manager.stocks.repository.JpaPortfolioElementRepository;
import ch.xxx.manager.stocks.repository.JpaSymbolRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class PortfolioStatisticServiceTest {
	@Mock
	JpaDailyQuoteRepository dailyQuoteRepository;
	@Mock
	CurrencyService currencyService;
	@Mock
	JpaSymbolRepository symbolRepository;
	@Mock
	JpaPortfolioElementRepository portfolioElementRepository;

	@InjectMocks
	PortfolioStatisticService service;

	private final List<CalcValuesDay> calcValuesDays = new ArrayList<>();
	private Symbol sp500Symbol;
	private Symbol euroStoxxSymbol;
	private Symbol msciChinaSymbol;

	@BeforeEach
	public void createTestData() {
		this.calcValuesDays.clear();
		this.calcValuesDays
				.add(new CalcValuesDay(LocalDate.now().minusDays(5L), BigDecimal.valueOf(1L), BigDecimal.valueOf(2L)));
		this.calcValuesDays
				.add(new CalcValuesDay(LocalDate.now().minusDays(4L), BigDecimal.valueOf(3L), BigDecimal.valueOf(4L)));
		this.calcValuesDays
				.add(new CalcValuesDay(LocalDate.now().minusDays(3L), BigDecimal.valueOf(5L), BigDecimal.valueOf(6L)));
		this.calcValuesDays
				.add(new CalcValuesDay(LocalDate.now().minusDays(2L), BigDecimal.valueOf(7L), BigDecimal.valueOf(8L)));
		this.calcValuesDays
				.add(new CalcValuesDay(LocalDate.now().minusDays(1L), BigDecimal.valueOf(9L), BigDecimal.valueOf(10L)));
		this.calcValuesDays.add(new CalcValuesDay(LocalDate.now(), BigDecimal.valueOf(11L), BigDecimal.valueOf(12L)));

		this.sp500Symbol = this.createSymbol(100L, ComparisonIndex.SP500.getSymbol(),
				ComparisonIndex.SP500.getName(), ComparisonIndex.SP500.getCurrencyKey());
		this.euroStoxxSymbol = this.createSymbol(101L, ComparisonIndex.EUROSTOXX50.getSymbol(),
				ComparisonIndex.EUROSTOXX50.getName(), ComparisonIndex.EUROSTOXX50.getCurrencyKey());
		this.msciChinaSymbol = this.createSymbol(102L, ComparisonIndex.MSCI_CHINA.getSymbol(),
				ComparisonIndex.MSCI_CHINA.getName(), ComparisonIndex.MSCI_CHINA.getCurrencyKey());
		this.sp500Symbol.setDailyQuotes(new LinkedHashSet<>());
		this.euroStoxxSymbol.setDailyQuotes(new LinkedHashSet<>());
		this.msciChinaSymbol.setDailyQuotes(new LinkedHashSet<>());
	}

	@Test
	public void calcCorrelationValues() {
		Double correlation = this.service.calculateCorrelation(this.calcValuesDays);
		Assertions.assertEquals(1.0D, correlation, 0.000000001D);
	}

	@Test
	public void calcCorrelationNegativeValues() {
		List<CalcValuesDay> negativeCorrelation = List.of(
				new CalcValuesDay(LocalDate.now().minusDays(4L), BigDecimal.ONE, BigDecimal.valueOf(12L)),
				new CalcValuesDay(LocalDate.now().minusDays(3L), BigDecimal.valueOf(2L), BigDecimal.valueOf(10L)),
				new CalcValuesDay(LocalDate.now().minusDays(2L), BigDecimal.valueOf(3L), BigDecimal.valueOf(8L)),
				new CalcValuesDay(LocalDate.now().minusDays(1L), BigDecimal.valueOf(4L), BigDecimal.valueOf(6L)),
				new CalcValuesDay(LocalDate.now(), BigDecimal.valueOf(5L), BigDecimal.valueOf(4L)));

		Double correlation = this.service.calculateCorrelation(negativeCorrelation);

		Assertions.assertEquals(1.0D, correlation, 0.000000001D);
	}

	@Test
	public void calcCorrelationNotPerfectlyCorrelated() {
		List<CalcValuesDay> values = List.of(
				new CalcValuesDay(LocalDate.now().minusDays(2L), BigDecimal.ONE, BigDecimal.valueOf(2L)),
				new CalcValuesDay(LocalDate.now().minusDays(1L), BigDecimal.valueOf(2L), BigDecimal.valueOf(3L)),
				new CalcValuesDay(LocalDate.now(), BigDecimal.valueOf(3L), BigDecimal.ONE));

		Double correlation = this.service.calculateCorrelation(values);

		Assertions.assertEquals(0.5D, correlation, 0.000000001D);
	}

	@Test
	public void calcCorrelationConstantValues() {
		List<CalcValuesDay> constantValues = List.of(
				new CalcValuesDay(LocalDate.now().minusDays(1L), BigDecimal.valueOf(5L), BigDecimal.valueOf(5L)),
				new CalcValuesDay(LocalDate.now(), BigDecimal.valueOf(5L), BigDecimal.valueOf(5L)));

		Double correlation = this.service.calculateCorrelation(constantValues);

		Assertions.assertEquals(0.0D, correlation, 0.000000001D);
	}

	@Test
	public void calcCorrelationEmpty() {
		Double correlation = this.service.calculateCorrelation(List.of());
		Assertions.assertEquals(0.0D, correlation, 0.000000001D);
	}

	@Test
	public void calcCorrelationOne() {
		Double correlation = this.service.calculateCorrelation(List.of(this.calcValuesDays.get(0)));
		Assertions.assertEquals(0.0D, correlation, 0.000000001D);
	}

	@Test
	public void calcLinRegReturnValues() {
		LinearRegressionResults calcLinRegReturn = this.service.calcLinRegReturn(this.calcValuesDays);
		Assertions.assertNotNull(calcLinRegReturn);
		Assertions.assertEquals(-1.0D, calcLinRegReturn.adderComp().doubleValue(), 0.000000001D);
		Assertions.assertEquals(-0.5D, calcLinRegReturn.adderDaily().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.5D, calcLinRegReturn.multiplierDaily().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.5D, calcLinRegReturn.multiplierComp().doubleValue(), 0.000000001D);
	}

	@Test
	public void calcLinRegReturnWithDifferentSlopes() {
		List<CalcValuesDay> values = List.of(
				new CalcValuesDay(LocalDate.now().minusDays(4L), BigDecimal.valueOf(1L), BigDecimal.valueOf(2L)),
				new CalcValuesDay(LocalDate.now().minusDays(3L), BigDecimal.valueOf(3L), BigDecimal.valueOf(6L)),
				new CalcValuesDay(LocalDate.now().minusDays(2L), BigDecimal.valueOf(5L), BigDecimal.valueOf(10L)),
				new CalcValuesDay(LocalDate.now().minusDays(1L), BigDecimal.valueOf(7L), BigDecimal.valueOf(14L)),
				new CalcValuesDay(LocalDate.now(), BigDecimal.valueOf(9L), BigDecimal.valueOf(18L)));

		LinearRegressionResults calcLinRegReturn = this.service.calcLinRegReturn(values);

		Assertions.assertEquals(0.5D, calcLinRegReturn.multiplierDaily().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.25D, calcLinRegReturn.multiplierComp().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.25D,
				calcLinRegReturn.multiplierDaily().subtract(calcLinRegReturn.multiplierComp()).doubleValue(),
				0.000000001D);
	}

	@Test
	public void calcLinRegReturnConstantValues() {
		List<CalcValuesDay> constantValues = List.of(
				new CalcValuesDay(LocalDate.now().minusDays(4L), BigDecimal.valueOf(7L), BigDecimal.valueOf(9L)),
				new CalcValuesDay(LocalDate.now().minusDays(3L), BigDecimal.valueOf(7L), BigDecimal.valueOf(9L)),
				new CalcValuesDay(LocalDate.now().minusDays(2L), BigDecimal.valueOf(7L), BigDecimal.valueOf(9L)),
				new CalcValuesDay(LocalDate.now().minusDays(1L), BigDecimal.valueOf(7L), BigDecimal.valueOf(9L)),
				new CalcValuesDay(LocalDate.now(), BigDecimal.valueOf(7L), BigDecimal.valueOf(9L)));

		LinearRegressionResults calcLinRegReturn = this.service.calcLinRegReturn(constantValues);

		Assertions.assertEquals(0.0D, calcLinRegReturn.multiplierDaily().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.0D, calcLinRegReturn.multiplierComp().doubleValue(), 0.000000001D);
		Assertions.assertEquals(2.0D, calcLinRegReturn.adderDaily().doubleValue(), 0.000000001D);
		Assertions.assertEquals(2.0D, calcLinRegReturn.adderComp().doubleValue(), 0.000000001D);
	}

	@Test
	public void calcLinRegReturnEmpty() {
		LinearRegressionResults calcLinRegReturn = this.service.calcLinRegReturn(List.of());
		Assertions.assertNotNull(calcLinRegReturn);
		Assertions.assertEquals(0.0D, calcLinRegReturn.adderComp().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.0D, calcLinRegReturn.adderDaily().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.0D, calcLinRegReturn.multiplierComp().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.0D, calcLinRegReturn.multiplierDaily().doubleValue(), 0.000000001D);
	}

	@Test
	public void calcLinRegReturnOne() {
		LinearRegressionResults calcLinRegReturn = this.service.calcLinRegReturn(List.of(this.calcValuesDays.get(0)));
		Assertions.assertNotNull(calcLinRegReturn);
		Assertions.assertEquals(0.0D, calcLinRegReturn.adderComp().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.0D, calcLinRegReturn.adderDaily().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.0D, calcLinRegReturn.multiplierComp().doubleValue(), 0.000000001D);
		Assertions.assertEquals(0.0D, calcLinRegReturn.multiplierDaily().doubleValue(), 0.000000001D);
	}

	@Test
	public void calculatePortfolioWithElementsCreatesElementValues() {
		Portfolio portfolio = this.createPortfolio(1L, CurrencyKey.EUR);
		Symbol symbol = this.createSymbol(10L, "AAPL", "Apple Inc.", CurrencyKey.EUR);
		symbol.setSectorStr("Technology");
		LocalDate today = LocalDate.now();
		this.addQuote(symbol, today.minusDays(1L), 100L);
		this.addQuote(symbol, today.minusMonths(2L), 90L);
		this.addQuote(symbol, today.minusMonths(7L), 85L);
		this.addQuote(symbol, today.minusYears(2L), 80L);
		this.addQuote(symbol, today.minusYears(3L), 70L);
		this.addQuote(symbol, today.minusYears(6L), 60L);
		this.addQuote(symbol, today.minusYears(11L), 50L);
		this.createPortfolioToSymbol(1L, portfolio, symbol, 100L, today.minusYears(1L), null);

		this.stubComparisonSymbols();
		this.stubCurrencyService(BigDecimal.ONE);
		when(this.portfolioElementRepository.findByPortfolioId(1L)).thenReturn(Optional.empty());

		PortfolioWithElements result = this.service.calculatePortfolioWithElements(portfolio, List.of());

		Assertions.assertSame(portfolio, result.portfolio());
		Assertions.assertEquals(1, result.portfolioElements().size());
		PortfolioElement element = result.portfolioElements().get(0);
		Assertions.assertEquals("AAPL", element.getSymbol());
		Assertions.assertEquals("Apple Inc.", element.getName());
		Assertions.assertEquals("Technology", element.getSector());
		Assertions.assertEquals(100L, element.getWeight());
		Assertions.assertEquals(CurrencyKey.EUR, element.getCurrencyKey());
		Assertions.assertSame(portfolio, element.getPortfolio());
		this.assertBigDecimal(100L, element.getLastClose());
		this.assertBigDecimal(90L, element.getMonth1());
		this.assertBigDecimal(85L, element.getMonth6());
		this.assertBigDecimal(80L, element.getYear1());
		this.assertBigDecimal(70L, element.getYear2());
		this.assertBigDecimal(60L, element.getYear5());
		this.assertBigDecimal(50L, element.getYear10());
		Assertions.assertTrue(result.dailyQuotesToRemove().isEmpty());
		Assertions.assertTrue(result.portfolioDailyQuotes().isEmpty());
		verify(this.symbolRepository).findBySymbolSingle("ivv");
		verify(this.symbolRepository).findBySymbolSingle("sxrt.de");
		verify(this.symbolRepository).findBySymbolSingle("icga.de");
		verify(this.portfolioElementRepository, never()).deleteAll(anyList());
	}

	@Test
	public void calculatePortfolioWithElementsConvertsCurrency() {
		Portfolio portfolio = this.createPortfolio(2L, CurrencyKey.EUR);
		Symbol symbol = this.createSymbol(20L, "TSLA", "Tesla Inc.", CurrencyKey.USD);
		LocalDate today = LocalDate.now();
		this.addQuote(symbol, today.minusDays(1L), 100L);
		this.createPortfolioToSymbol(2L, portfolio, symbol, 50L, today.minusYears(1L), null);

		this.stubComparisonSymbols();
		this.stubCurrencyService(BigDecimal.valueOf(2L));
		when(this.portfolioElementRepository.findByPortfolioId(2L)).thenReturn(Optional.empty());

		PortfolioWithElements result = this.service.calculatePortfolioWithElements(portfolio, List.of());

		PortfolioElement element = result.portfolioElements().get(0);
		Assertions.assertEquals(CurrencyKey.USD, element.getCurrencyKey());
		this.assertBigDecimal(50L, element.getLastClose());
		this.assertBigDecimal(0L, element.getMonth1());
	}

	@Test
	public void calculatePortfolioWithElementsReusesExistingElement() {
		Portfolio portfolio = this.createPortfolio(3L, CurrencyKey.EUR);
		Symbol symbol = this.createSymbol(30L, "GOOG", "Alphabet Inc.", CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		this.addQuote(symbol, today.minusDays(1L), 200L);
		this.createPortfolioToSymbol(3L, portfolio, symbol, 10L, today.minusYears(1L), null);
		PortfolioElement existingElement = new PortfolioElement();
		existingElement.setSymbol("GOOG");
		existingElement.setName("old name");

		this.stubComparisonSymbols();
		this.stubCurrencyService(BigDecimal.ONE);
		when(this.portfolioElementRepository.findByPortfolioId(3L)).thenReturn(Optional.of(existingElement));

		PortfolioWithElements result = this.service.calculatePortfolioWithElements(portfolio, List.of());

		Assertions.assertEquals(1, result.portfolioElements().size());
		Assertions.assertSame(existingElement, result.portfolioElements().get(0));
		Assertions.assertEquals("Alphabet Inc.", existingElement.getName());
		Assertions.assertEquals(10L, existingElement.getWeight());
		Assertions.assertSame(portfolio, existingElement.getPortfolio());
		verify(this.portfolioElementRepository, never()).deleteAll(anyList());
	}

	@Test
	public void calculatePortfolioWithElementsDeletesRemovedElements() {
		Portfolio portfolio = this.createPortfolio(4L, CurrencyKey.EUR);
		Symbol activeSymbol = this.createSymbol(40L, "MSFT", "Microsoft Corp.", CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		this.addQuote(activeSymbol, today.minusDays(1L), 100L);
		this.createPortfolioToSymbol(4L, portfolio, activeSymbol, 100L, today.minusYears(1L), null);
		Symbol removedSymbol = this.createSymbol(41L, "OLD", "Old Corp.", CurrencyKey.EUR);
		this.createPortfolioToSymbol(5L, portfolio, removedSymbol, 0L, today.minusYears(2L),
				today.minusYears(1L));
		PortfolioElement removedElement = new PortfolioElement();
		removedElement.setSymbol("OLD");

		this.stubComparisonSymbols();
		this.stubCurrencyService(BigDecimal.ONE);
		when(this.portfolioElementRepository.findByPortfolioId(4L)).thenReturn(Optional.of(removedElement));

		PortfolioWithElements result = this.service.calculatePortfolioWithElements(portfolio, List.of());

		Assertions.assertEquals(1, result.portfolioElements().size());
		Assertions.assertEquals("MSFT", result.portfolioElements().get(0).getSymbol());
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Iterable<PortfolioElement>> captor = ArgumentCaptor.forClass(Iterable.class);
		verify(this.portfolioElementRepository).deleteAll(captor.capture());
		List<PortfolioElement> deletedElements = StreamSupport.stream(captor.getValue().spliterator(), false)
				.toList();
		Assertions.assertEquals(1, deletedElements.size());
		Assertions.assertSame(removedElement, deletedElements.get(0));
	}

	@Test
	public void calculatePortfolioWithElementsExcludesPortfolioMarker() {
		Portfolio portfolio = this.createPortfolio(5L, CurrencyKey.EUR);
		Symbol markerSymbol = this.createSymbol(50L, "abcdef" + ServiceUtils.PORTFOLIO_MARKER, "Portfolio Marker",
				CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		this.createPortfolioToSymbol(6L, portfolio, markerSymbol, 100L, today.minusYears(1L), null);

		this.stubComparisonSymbols();
		when(this.portfolioElementRepository.findByPortfolioId(5L)).thenReturn(Optional.empty());

		PortfolioWithElements result = this.service.calculatePortfolioWithElements(portfolio, List.of());

		Assertions.assertTrue(result.portfolioElements().isEmpty());
		verify(this.portfolioElementRepository, never()).deleteAll(anyList());
	}

	@Test
	public void calculatePortfolioWithElementsEmptyPortfolioReturnsZeroStatistics() {
		Portfolio portfolio = this.createPortfolio(6L, CurrencyKey.EUR);

		this.stubComparisonSymbols();
		when(this.portfolioElementRepository.findByPortfolioId(6L)).thenReturn(Optional.empty());

		PortfolioWithElements result = this.service.calculatePortfolioWithElements(portfolio, List.of());

		Assertions.assertTrue(result.portfolioElements().isEmpty());
		Assertions.assertEquals(0.0D, portfolio.getYear1CorrelationSp500(), 0.000000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear1LinRegReturnSp500(), 0.000000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear1SigmaSp500(), 0.000000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear1SigmaPortfolio(), 0.000000001D);
	}

	@Test
	public void calculatePortfolioWithElementsCalculatesCorrelations() {
		Portfolio portfolio = this.createPortfolio(7L, CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		LocalDate firstDay = today.minusDays(300L);
		LocalDate secondDay = today.minusDays(200L);
		LocalDate thirdDay = today.minusDays(100L);
		List<DailyQuote> portfolioQuotes = List.of(this.createQuote("PF", CurrencyKey.EUR, firstDay, 10L),
				this.createQuote("PF", CurrencyKey.EUR, secondDay, 20L),
				this.createQuote("PF", CurrencyKey.EUR, thirdDay, 30L));
		this.addQuote(this.sp500Symbol, firstDay, 20L);
		this.addQuote(this.sp500Symbol, secondDay, 40L);
		this.addQuote(this.sp500Symbol, thirdDay, 60L);

		this.stubComparisonSymbols();
		this.stubCurrencyService(BigDecimal.ONE);
		when(this.portfolioElementRepository.findByPortfolioId(7L)).thenReturn(Optional.empty());

		PortfolioWithElements result = this.service.calculatePortfolioWithElements(portfolio, portfolioQuotes);

		Assertions.assertEquals(1.0D, portfolio.getYear10CorrelationSp500(), 0.000000001D);
		Assertions.assertEquals(1.0D, portfolio.getYear5CorrelationSp500(), 0.000000001D);
		Assertions.assertEquals(1.0D, portfolio.getYear2CorrelationSp500(), 0.000000001D);
		Assertions.assertEquals(1.0D, portfolio.getYear1CorrelationSp500(), 0.000000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear1CorrelationEuroStoxx50(), 0.000000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear1LinRegReturnSp500(), 0.000000001D);
		Assertions.assertEquals(portfolioQuotes, result.portfolioDailyQuotes());
	}

	@Test
	public void calculatePortfolioWithElementsCalculatesSigmas() {
		Portfolio portfolio = this.createPortfolio(8L, CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		LocalDate firstDay = today.minusYears(13L);
		LocalDate secondDay = today.minusYears(12L);
		LocalDate thirdDay = today.minusYears(11L);
		List<DailyQuote> portfolioQuotes = List.of(this.createQuote("PF", CurrencyKey.EUR, firstDay, 100L),
				this.createQuote("PF", CurrencyKey.EUR, secondDay, 100L),
				this.createQuote("PF", CurrencyKey.EUR, thirdDay, 200L));
		this.addQuote(this.sp500Symbol, firstDay, 100L);
		this.addQuote(this.sp500Symbol, secondDay, 100L);
		this.addQuote(this.sp500Symbol, thirdDay, 200L);
		double expectedSigma = 2.0D * Math.sqrt(2.0D);

		this.stubComparisonSymbols();
		when(this.portfolioElementRepository.findByPortfolioId(8L)).thenReturn(Optional.empty());

		this.service.calculatePortfolioWithElements(portfolio, portfolioQuotes);

		Assertions.assertEquals(expectedSigma, portfolio.getYear10SigmaPortfolio(), 0.000001D);
		Assertions.assertEquals(expectedSigma, portfolio.getYear5SigmaPortfolio(), 0.000001D);
		Assertions.assertEquals(expectedSigma, portfolio.getYear2SigmaPortfolio(), 0.000001D);
		Assertions.assertEquals(expectedSigma, portfolio.getYear1SigmaPortfolio(), 0.000001D);
		Assertions.assertEquals(expectedSigma, portfolio.getYear1SigmaSp500(), 0.000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear1SigmaEuroStoxx50(), 0.000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear1SigmaMsciChina(), 0.000001D);
	}

	@Test
	public void calculatePortfolioWithElementsHandlesRemovedSymbolsWithoutDeleting() {
		Portfolio portfolio = this.createPortfolio(9L, CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		Symbol removedMarkerWithWeight = this.createSymbol(90L, "aaa" + ServiceUtils.PORTFOLIO_MARKER,
				"Marker With Weight", CurrencyKey.EUR);
		this.createPortfolioToSymbol(7L, portfolio, removedMarkerWithWeight, 1L, today.minusYears(2L),
				today.minusYears(1L));
		Symbol removedMarkerWithoutWeight = this.createSymbol(91L, "bbb" + ServiceUtils.PORTFOLIO_MARKER,
				"Marker Without Weight", CurrencyKey.EUR);
		this.createPortfolioToSymbol(8L, portfolio, removedMarkerWithoutWeight, 0L, today.minusYears(2L),
				today.minusYears(1L));

		this.stubComparisonSymbols();
		when(this.portfolioElementRepository.findByPortfolioId(9L)).thenReturn(Optional.empty());

		PortfolioWithElements result = this.service.calculatePortfolioWithElements(portfolio, List.of());

		Assertions.assertTrue(result.portfolioElements().isEmpty());
		verify(this.portfolioElementRepository, never()).deleteAll(anyList());
	}

	@Test
	public void calculatePortfolioWithElementsIgnoresMarkerPortfolioElements() {
		Portfolio portfolio = this.createPortfolio(10L, CurrencyKey.EUR);
		Symbol symbol = this.createSymbol(95L, "ZZZ", "Zeta Corp.", CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		this.addQuote(symbol, today.minusDays(1L), 100L);
		this.createPortfolioToSymbol(9L, portfolio, symbol, 100L, today.minusYears(1L), null);
		PortfolioElement markerElement = new PortfolioElement();
		markerElement.setSymbol("ccc" + ServiceUtils.PORTFOLIO_MARKER);

		this.stubComparisonSymbols();
		this.stubCurrencyService(BigDecimal.ONE);
		when(this.portfolioElementRepository.findByPortfolioId(10L)).thenReturn(Optional.of(markerElement));

		PortfolioWithElements result = this.service.calculatePortfolioWithElements(portfolio, List.of());

		Assertions.assertEquals(1, result.portfolioElements().size());
		PortfolioElement element = result.portfolioElements().get(0);
		Assertions.assertNotSame(markerElement, element);
		Assertions.assertEquals("ZZZ", element.getSymbol());
	}

	@Test
	public void calculatePortfolioWithElementsIgnoresZeroValuedQuotes() {
		Portfolio portfolio = this.createPortfolio(11L, CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		LocalDate firstDay = today.minusDays(300L);
		LocalDate secondDay = today.minusDays(200L);
		LocalDate thirdDay = today.minusDays(100L);
		List<DailyQuote> portfolioQuotes = List.of(this.createQuote("PF", CurrencyKey.EUR, firstDay, 0L),
				this.createQuote("PF", CurrencyKey.EUR, secondDay, 10L),
				this.createQuote("PF", CurrencyKey.EUR, thirdDay, 20L));
		this.addQuote(this.sp500Symbol, firstDay, 5L);
		this.addQuote(this.sp500Symbol, secondDay, 10L);
		this.addQuote(this.sp500Symbol, thirdDay, 20L);

		this.stubComparisonSymbols();
		this.stubCurrencyService(BigDecimal.ONE);
		when(this.portfolioElementRepository.findByPortfolioId(11L)).thenReturn(Optional.empty());

		this.service.calculatePortfolioWithElements(portfolio, portfolioQuotes);

		Assertions.assertEquals(1.0D, portfolio.getYear1CorrelationSp500(), 0.000000001D);
	}

	@Test
	public void calculatePortfolioWithElementsHandlesDivideByZeroInLinRegElement() {
		Portfolio portfolio = this.createPortfolio(14L, CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		LocalDate firstDay = today.minusDays(350L);
		LocalDate secondDay = today.minusDays(250L);
		LocalDate thirdDay = today.minusDays(150L);
		LocalDate fourthDay = today.minusDays(50L);
		List<DailyQuote> portfolioQuotes = List.of(this.createQuote("PF", CurrencyKey.EUR, firstDay, 10L),
				this.createQuote("PF", CurrencyKey.EUR, secondDay, 20L),
				this.createQuote("PF", CurrencyKey.EUR, thirdDay, 40L),
				this.createQuote("PF", CurrencyKey.EUR, fourthDay, 120L));
		this.addQuote(this.sp500Symbol, firstDay, 0L);
		this.addQuote(this.sp500Symbol, secondDay, 10L);
		this.addQuote(this.sp500Symbol, thirdDay, 10L);
		this.addQuote(this.sp500Symbol, fourthDay, 15L);

		this.stubComparisonSymbols();
		this.stubCurrencyService(BigDecimal.ONE);
		when(this.portfolioElementRepository.findByPortfolioId(14L)).thenReturn(Optional.empty());

		this.service.calculatePortfolioWithElements(portfolio, portfolioQuotes);

		Assertions.assertEquals(-0.01D, portfolio.getYear1LinRegReturnSp500(), 0.000000001D);
		Assertions.assertEquals(-0.01D, portfolio.getYear2LinRegReturnSp500(), 0.000000001D);
		Assertions.assertEquals(-0.01D, portfolio.getYear10LinRegReturnSp500(), 0.000000001D);
	}

	@Test
	public void calculatePortfolioWithElementsHandlesDivideByZeroInCalcClosePercentage() {
		Portfolio portfolio = this.createPortfolio(15L, CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		LocalDate firstDay = today.minusYears(13L);
		LocalDate secondDay = today.minusYears(12L);
		List<DailyQuote> portfolioQuotes = List.of(this.createQuote("PF", CurrencyKey.EUR, firstDay, 0L),
				this.createQuote("PF", CurrencyKey.EUR, secondDay, 10L));

		this.stubComparisonSymbols();
		when(this.portfolioElementRepository.findByPortfolioId(15L)).thenReturn(Optional.empty());

		this.service.calculatePortfolioWithElements(portfolio, portfolioQuotes);

		Assertions.assertEquals(0.0D, portfolio.getYear10SigmaPortfolio(), 0.000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear5SigmaPortfolio(), 0.000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear2SigmaPortfolio(), 0.000001D);
		Assertions.assertEquals(0.0D, portfolio.getYear1SigmaPortfolio(), 0.000001D);
	}

	@Test
	public void calculatePortfolioWithElementsSkipsDatesWithoutDailyQuoteCurrency() {
		Portfolio portfolio = this.createPortfolio(12L, CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		LocalDate firstDay = today.minusDays(300L);
		LocalDate secondDay = today.minusDays(200L);
		LocalDate thirdDay = today.minusDays(100L);
		List<DailyQuote> portfolioQuotes = List.of(this.createQuote("PF", CurrencyKey.EUR, firstDay, 10L),
				this.createQuote("PF", CurrencyKey.EUR, secondDay, 20L),
				this.createQuote("PF", CurrencyKey.EUR, thirdDay, 30L));
		this.addQuote(this.sp500Symbol, firstDay, 20L);
		this.addQuote(this.sp500Symbol, secondDay, 40L);
		this.addQuote(this.sp500Symbol, thirdDay, 60L);

		this.stubComparisonSymbols();
		when(this.currencyService.getCurrencyQuote(any(LocalDate.class), any(CurrencyKey.class),
				eq(CurrencyKey.EUR))).thenReturn(Optional.empty());
		when(this.currencyService.getCurrencyQuote(any(LocalDate.class), any(CurrencyKey.class),
				eq(CurrencyKey.USD))).thenAnswer(invocation -> Optional.of(this.createPortfolioCurrency(
						invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
						BigDecimal.ONE)));
		when(this.portfolioElementRepository.findByPortfolioId(12L)).thenReturn(Optional.empty());

		this.service.calculatePortfolioWithElements(portfolio, portfolioQuotes);

		Assertions.assertEquals(0.0D, portfolio.getYear1CorrelationSp500(), 0.000000001D);
		verify(this.currencyService, never()).getCurrencyQuote(any(LocalDate.class), any(CurrencyKey.class),
				eq(CurrencyKey.USD));
	}

	@Test
	public void calculatePortfolioWithElementsSkipsDatesWithoutComparisonCurrency() {
		Portfolio portfolio = this.createPortfolio(13L, CurrencyKey.EUR);
		LocalDate today = LocalDate.now();
		LocalDate firstDay = today.minusDays(300L);
		LocalDate secondDay = today.minusDays(200L);
		LocalDate thirdDay = today.minusDays(100L);
		List<DailyQuote> portfolioQuotes = List.of(this.createQuote("PF", CurrencyKey.EUR, firstDay, 10L),
				this.createQuote("PF", CurrencyKey.EUR, secondDay, 20L),
				this.createQuote("PF", CurrencyKey.EUR, thirdDay, 30L));
		this.addQuote(this.sp500Symbol, firstDay, 20L);
		this.addQuote(this.sp500Symbol, secondDay, 40L);
		this.addQuote(this.sp500Symbol, thirdDay, 60L);

		this.stubComparisonSymbols();
		when(this.currencyService.getCurrencyQuote(any(LocalDate.class), any(CurrencyKey.class),
				eq(CurrencyKey.EUR))).thenAnswer(invocation -> Optional.of(this.createPortfolioCurrency(
						invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
						BigDecimal.ONE)));
		when(this.currencyService.getCurrencyQuote(any(LocalDate.class), any(CurrencyKey.class),
				eq(CurrencyKey.USD))).thenReturn(Optional.empty());
		when(this.portfolioElementRepository.findByPortfolioId(13L)).thenReturn(Optional.empty());

		this.service.calculatePortfolioWithElements(portfolio, portfolioQuotes);

		Assertions.assertEquals(0.0D, portfolio.getYear1CorrelationSp500(), 0.000000001D);
		verify(this.currencyService, atLeastOnce()).getCurrencyQuote(any(LocalDate.class), any(CurrencyKey.class),
				eq(CurrencyKey.USD));
	}

	private Portfolio createPortfolio(Long id, CurrencyKey currencyKey) {
		Portfolio portfolio = new Portfolio();
		portfolio.setId(id);
		portfolio.setName("Test Portfolio");
		portfolio.setCurrencyKey(currencyKey);
		return portfolio;
	}

	private Symbol createSymbol(Long id, String symbol, String name, CurrencyKey currencyKey) {
		return new Symbol(id, symbol, name, currencyKey, QuoteSource.YAHOO);
	}

	private PortfolioToSymbol createPortfolioToSymbol(Long id, Portfolio portfolio, Symbol symbol, Long weight,
			LocalDate changedAt, LocalDate removedAt) {
		PortfolioToSymbol portfolioToSymbol = new PortfolioToSymbol(id, portfolio, symbol, weight, changedAt,
				removedAt);
		portfolio.getPortfolioToSymbols().add(portfolioToSymbol);
		return portfolioToSymbol;
	}

	private DailyQuote addQuote(Symbol symbol, LocalDate day, long adjClose) {
		DailyQuote dailyQuote = this.createQuote(symbol.getSymbol(), symbol.getCurrencyKey(), day, adjClose);
		dailyQuote.setSymbol(symbol);
		symbol.getDailyQuotes().add(dailyQuote);
		return dailyQuote;
	}

	private DailyQuote createQuote(String symbolKey, CurrencyKey currencyKey, LocalDate day, long adjClose) {
		BigDecimal value = BigDecimal.valueOf(adjClose);
		return new DailyQuote(null, symbolKey, value, value, value, value, value, 1000L, day, null, currencyKey, null,
				null);
	}

	private void stubComparisonSymbols() {
		when(this.symbolRepository.findBySymbolSingle(ComparisonIndex.SP500.getSymbol().toLowerCase()))
				.thenReturn(List.of(this.sp500Symbol));
		when(this.symbolRepository.findBySymbolSingle(ComparisonIndex.EUROSTOXX50.getSymbol().toLowerCase()))
				.thenReturn(List.of(this.euroStoxxSymbol));
		when(this.symbolRepository.findBySymbolSingle(ComparisonIndex.MSCI_CHINA.getSymbol().toLowerCase()))
				.thenReturn(List.of(this.msciChinaSymbol));
	}

	private void stubCurrencyService(BigDecimal conversionRate) {
		when(this.currencyService.getCurrencyQuote(any(LocalDate.class), any(CurrencyKey.class),
				any(CurrencyKey.class))).thenAnswer(invocation -> {
					LocalDate day = invocation.getArgument(0);
					CurrencyKey from = invocation.getArgument(1);
					CurrencyKey to = invocation.getArgument(2);
					BigDecimal close = from.equals(to) ? BigDecimal.ONE : conversionRate;
					return Optional.of(new Currency(day, from, to, close, close, close, close));
				});
	}

	private Currency createPortfolioCurrency(LocalDate day, CurrencyKey from, CurrencyKey to, BigDecimal close) {
		return new Currency(day, from, to, close, close, close, close);
	}

	private void assertBigDecimal(long expected, BigDecimal actual) {
		Assertions.assertNotNull(actual);
		Assertions.assertEquals(0, BigDecimal.valueOf(expected).compareTo(actual),
				() -> "Expected " + expected + " but was " + actual);
	}
}
