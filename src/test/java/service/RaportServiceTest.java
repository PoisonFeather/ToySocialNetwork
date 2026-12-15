package service;

import domain.CererePrietenie;
import domain.FriendRequestStatus;
import domain.Prietenie;
import domain.Utilizator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import repository.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RaportServiceTest {

    @Mock
    private Repository<Long, Utilizator> repoUtilizatori;
    @Mock
    private Repository<Long, Prietenie> repoPrietenii;
    @Mock
    private Repository<Long, CererePrietenie> repoCereri;

    private RaportService raportService;

    private Utilizator u1, u2, u3, u4;

    @BeforeEach
    void setUp() {
        raportService = new RaportService(repoUtilizatori, repoPrietenii, repoCereri);
        u1 = new Utilizator("Ana", "Pop"); u1.setId(1L);
        u2 = new Utilizator("Ion", "Ionescu"); u2.setId(2L);
        u3 = new Utilizator("Maria", "Albu"); u3.setId(3L);
        u4 = new Utilizator("Dan", "Barbu"); u4.setId(4L);
    }

    @Test
    void testGetIstoricPerioada_ValidAndSorted() {
        Prietenie p = new Prietenie(1L, 2L);
        p.setDate(LocalDateTime.of(2026, 5, 10, 14, 0));

        CererePrietenie c = new CererePrietenie(3L, 1L, FriendRequestStatus.PENDING,
                LocalDateTime.of(2026, 5, 5, 10, 0));

        when(repoPrietenii.findAll()).thenReturn(List.of(p));
        when(repoCereri.findAll()).thenReturn(List.of(c));
        when(repoUtilizatori.findOne(2L)).thenReturn(Optional.of(u2));
        when(repoUtilizatori.findOne(3L)).thenReturn(Optional.of(u3));

        var result = raportService.getIstoricPerioada(1L, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31));

        assertEquals(2, result.size());
        assertTrue(result.get(0).tip().startsWith("CERERE"));
        assertEquals("PRIETENIE", result.get(1).tip());
        verify(repoPrietenii, times(1)).findAll();
    }

    @Test
    void testGetIstoricPerioada_InvalidDates_ThrowsException() {
        assertThrows(IllegalArgumentException.class, () ->
                raportService.getIstoricPerioada(1L, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 5, 1)));
    }

    @Test
    void testGetTopNUtilizatori_TieBreaking() {
        Prietenie p12 = new Prietenie(1L, 2L);
        Prietenie p13 = new Prietenie(1L, 3L);
        Prietenie p24 = new Prietenie(2L, 4L);

        when(repoUtilizatori.findAll()).thenReturn(List.of(u1, u2, u3, u4));
        when(repoPrietenii.findAll()).thenReturn(List.of(p12, p13, p24));

        var top2 = raportService.getTopNUtilizatori(2);

        assertEquals(2, top2.size());
        assertEquals(2L, top2.get(0).user().getId()); // Ion Ionescu (2 prieteni)
        assertEquals(1L, top2.get(1).user().getId()); // Ana Pop (2 prieteni)
        assertThrows(IllegalArgumentException.class, () -> raportService.getTopNUtilizatori(0));
    }

    @Test
    void testGetSugestiiPrietenie_MutualFriends() {
        // u1 prieten cu u2 si u3; u2 si u3 sunt prieteni cu u4 => u4 are 2 prieteni comuni cu u1
        when(repoUtilizatori.findAll()).thenReturn(List.of(u1, u2, u3, u4));
        when(repoPrietenii.findAll()).thenReturn(List.of(
                new Prietenie(1L, 2L),
                new Prietenie(1L, 3L),
                new Prietenie(2L, 4L),
                new Prietenie(3L, 4L)
        ));

        var sugestii = raportService.getSugestiiPrietenie(1L);

        assertEquals(1, sugestii.size());
        assertEquals(4L, sugestii.get(0).user().getId());
        assertEquals(2L, sugestii.get(0).prieteniComuni());
    }

    @Test
    void testGetStatistici() {
        Prietenie p = new Prietenie(1L, 2L);
        p.setDate(LocalDateTime.of(2026, 4, 12, 9, 0));
        CererePrietenie c1 = new CererePrietenie(1L, 3L, FriendRequestStatus.PENDING, LocalDateTime.now());
        CererePrietenie c2 = new CererePrietenie(2L, 1L, FriendRequestStatus.APPROVED, LocalDateTime.now());

        when(repoPrietenii.findAll()).thenReturn(List.of(p));
        when(repoCereri.findAll()).thenReturn(List.of(c1, c2));

        var stats = raportService.getStatistici(1L);

        assertEquals(3, stats.cereriPeStatus().size());
        assertEquals(1, stats.prieteniiPeLuni().size());
        assertEquals(1L, stats.prieteniiPeLuni().get(0).count());
    }
}
