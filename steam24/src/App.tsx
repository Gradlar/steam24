import { useCallback, useEffect, useMemo, useState } from "react";

const COLORS = ["#1f4fd8", "#e8590c"];
const nf = new Intl.NumberFormat("fr-FR");

const steamCoverUrl = (appid) =>
  `https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/${appid}/library_600x900.jpg`;

async function api(path, options) {
  const res = await fetch(path, options);
  if (!res.ok) {
    const err = new Error(String(res.status));
    err.status = res.status;
    throw err;
  }
  return res.json();
}

function checkImageUrl(url) {
  return new Promise((resolve) => {
    const img = new Image();
    img.onload = () => resolve(url);
    img.onerror = () => resolve(null);
    img.src = url;
  });
}

async function fetchPlayersCount(appid) {
  try {
    const data = await api(`/api/steam/apps/${appid}/players`);
    return typeof data?.players === "number" ? data.players : null;
  } catch {
    return null;
  }
}

async function evaluateCandidate(candidate) {
  const [players, imageUrl] = await Promise.all([
    fetchPlayersCount(candidate.appid),
    checkImageUrl(steamCoverUrl(candidate.appid)),
  ]);

  if (typeof players !== "number" || !imageUrl) {
    return null;
  }

  return {
    ...candidate,
    imageUrl,
    players,
  };
}

async function fetchTwoValidGames() {
  const top100 = await api("/api/steam/top100");
  if (!Array.isArray(top100) || top100.length < 2) {
    throw new Error("Top 100 indisponible");
  }

  const shuffled = [...top100].sort(() => Math.random() - 0.5);
  const validPicks = [];
  const seenIds = new Set();
  const batchSize = 4;

  for (let i = 0; i < shuffled.length && validPicks.length < 2; i += batchSize) {
    const batch = shuffled.slice(i, i + batchSize).filter((g) => {
      if (!g?.appid || seenIds.has(g.appid)) return false;
      seenIds.add(g.appid);
      return true;
    });

    if (batch.length === 0) continue;

    const results = await Promise.all(batch.map(evaluateCandidate));
    for (const item of results) {
      if (item && !validPicks.some((existing) => existing.appid === item.appid)) {
        validPicks.push(item);
        if (validPicks.length === 2) break;
      }
    }
  }

  if (validPicks.length < 2) {
    throw new Error("Impossible de trouver 2 jeux avec un compteur de joueurs");
  }

  return validPicks;
}

function GameCardVisual({ game }) {
  if (game.imageUrl) {
    return (
      <img
        src={game.imageUrl}
        alt={game.name}
        style={{
          display: "block",
          width: "100%",
          height: "auto",
          borderRadius: "10px",
        }}
      />
    );
  }

  return (
    <div
      style={{
        width: "100%",
        aspectRatio: "16 / 9",
        borderRadius: "10px",
        backgroundColor: "#1e293b",
        color: "#cbd5e1",
        display: "flex",
        flexDirection: "column",
        alignItems: "center",
        justifyContent: "center",
        gap: "0.35rem",
        padding: "1rem",
        textAlign: "center",
      }}
    >
      <span style={{ fontWeight: 700, fontSize: "1.1rem" }}>{game.name}</span>
      <span style={{ fontSize: "0.85rem", opacity: 0.75 }}>Aperçu indisponible</span>
    </div>
  );
}

export default function App() {
  const [games, setGames] = useState([null, null]);
  const [guess, setGuess] = useState(null);
  const [score, setScore] = useState({ wins: 0, total: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const loadNewRound = useCallback(async () => {
    setLoading(true);
    setGuess(null);
    setError(null);

    try {
      const picked = await fetchTwoValidGames();
      setGames(picked);
      setLoading(false);
    } catch {
      setError("Impossible de récupérer deux jeux valides depuis l'API Spring Boot (port 8080).");
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadNewRound();
  }, [loadNewRound]);

  const readyToGuess = !loading && games[0] !== null && games[1] !== null;
  const revealed = guess !== null;

  const winnerIndex = useMemo(() => {
    if (!readyToGuess) return null;
    if (games[0].players === games[1].players) return -1;
    return games[0].players > games[1].players ? 0 : 1;
  }, [readyToGuess, games]);

  const handleGuess = (index) => {
    if (revealed || !readyToGuess) return;
    setGuess(index);
    const isWin = winnerIndex === -1 || winnerIndex === index;
    setScore((s) => ({
      wins: s.wins + (isWin ? 1 : 0),
      total: s.total + 1,
    }));
  };

  const isCorrect = revealed && (winnerIndex === -1 || guess === winnerIndex);

  return (
    <main
      className="page"
      style={{
        maxWidth: "960px",
        margin: "0 auto",
        padding: "2rem 1.5rem",
      }}
    >
      <header className="top">
        <h1>Steam 24</h1>
        <p>
          Devine quel jeu Steam compte le plus de joueurs connectés en ce moment.
          {score.total > 0 && (
            <strong>
              {" "}
              — Score : {score.wins} / {score.total}
            </strong>
          )}
        </p>
      </header>

      {error && (
        <p className="notice error" role="alert">
          {error}
        </p>
      )}

      <section
        className="lanes"
        aria-label="Duel de jeux"
        style={{
          display: "grid",
          gridTemplateColumns: "repeat(auto-fit, minmax(300px, 1fr))",
          alignItems: "start",
          gap: "2rem",
          marginTop: "1.5rem",
        }}
      >
        {games.map((g, i) => {
          const isWinner = revealed && winnerIndex === i;
          const isPicked = guess === i;
          return (
            <div
              key={g ? g.appid : i}
              className="lane"
              style={{
                "--c": COLORS[i],
                display: "flex",
                flexDirection: "column",
                gap: "1rem",
                padding: "1rem",
                borderRadius: "14px",
                border: isWinner
                  ? "3px solid #16a34a"
                  : isPicked
                  ? "3px solid #dc2626"
                  : undefined,
              }}
            >
              {g ? (
                <GameCardVisual game={g} />
              ) : (
                <div
                  style={{
                    width: "100%",
                    aspectRatio: "2 / 3",
                    borderRadius: "10px",
                    backgroundColor: "#1e293b",
                  }}
                />
              )}

              <span className="lane-name" style={{ fontSize: "1.35rem", fontWeight: 700 }}>
                {g ? g.name : "Recherche d'un jeu..."}
              </span>

              {!revealed ? (
                <button
                  type="button"
                  disabled={!readyToGuess}
                  onClick={() => handleGuess(i)}
                  style={{
                    padding: "0.85rem 1.1rem",
                    fontSize: "1rem",
                    cursor: readyToGuess ? "pointer" : "wait",
                    fontWeight: 700,
                  }}
                >
                  {loading ? "Chargement des jeux..." : "C'est lui qui a le plus de joueurs !"}
                </button>
              ) : (
                <div style={{ fontSize: "1.6rem", fontWeight: 800, color: COLORS[i] }}>
                  {`${nf.format(g.players)} joueurs`}
                  {isWinner && " 🏆"}
                </div>
              )}
            </div>
          );
        })}
      </section>

      {revealed && (
        <section
          className="notice"
          style={{
            display: "flex",
            justifyContent: "space-between",
            alignItems: "center",
            flexWrap: "wrap",
            gap: "1rem",
            marginTop: "2rem",
            padding: "1.25rem 1.5rem",
            backgroundColor: isCorrect ? "#dcfce7" : "#fee2e2",
            color: isCorrect ? "#166534" : "#991b1b",
            fontWeight: 600,
          }}
        >
          <span>
            {winnerIndex === -1
              ? "Égalité parfaite ! Point accordé."
              : isCorrect
              ? `Bravo ! ${games[winnerIndex].name} a bien plus de joueurs connectés.`
              : `Raté ! C'était ${games[winnerIndex].name} qui était devant.`}
          </span>
          <button
            type="button"
            onClick={loadNewRound}
            style={{
              padding: "0.7rem 1.3rem",
              fontSize: "1rem",
              fontWeight: 700,
              cursor: "pointer",
            }}
          >
            Manche suivante →
          </button>
        </section>
      )}
    </main>
  );
}