import math
from pathlib import Path

import matplotlib.pyplot as plt
from matplotlib.ticker import FuncFormatter
import numpy as np
import pandas as pd


def resolve_experiments_dir() -> Path:
    here = Path(__file__).resolve()
    coursework_root = here.parent.parent
    return coursework_root / "output" / "experiments"


def comma_fmt(decimals: int | None = None):
    def _fmt(val, _pos=None):
        if decimals is None:
            if abs(val - round(val)) < 1e-9:
                s = f"{int(round(val)):,}".replace(",", " ")
            else:
                s = f"{val:g}"
        elif decimals == 0:
            s = f"{int(round(val)):,}".replace(",", " ")
        else:
            s = f"{val:,.{decimals}f}".replace(",", " ")
        return s.replace(".", ",")

    return FuncFormatter(_fmt)


def compute_recommended_t_per(transient_csv: Path, day_len: float = 960.0) -> float:
    df = pd.read_csv(transient_csv, sep=";")
    l_cols = [c for c in df.columns if c.startswith("L_run")]
    t_vals = df["t_min"].to_numpy()
    p_diffs = df["p_max_diff_pct"].to_numpy()
    mean_l = df[l_cols].mean(axis=1).to_numpy()
    final_mean_l = float(mean_l[-1])

    steady_t = float(t_vals[-1])
    for k in range(len(t_vals)):
        if t_vals[k] < 240.0 - 1e-9:
            continue
        sub_p = p_diffs[k:]
        sub_l = np.abs(mean_l[k:] - final_mean_l) / final_mean_l if final_mean_l > 0.0 else np.zeros_like(mean_l[k:])
        if np.all(sub_p < 2.0) and np.all(sub_l < 0.15):
            steady_t = float(t_vals[k])
            break
    return max(day_len, math.ceil(steady_t / day_len) * day_len)


def setup_matplotlib():
    plt.rcParams.update({
        "font.family": "DejaVu Sans",
        "font.size": 11,
        "axes.titlesize": 12,
        "axes.labelsize": 11.5,
        "xtick.labelsize": 10.5,
        "ytick.labelsize": 10.5,
        "legend.fontsize": 10,
        "figure.dpi": 150,
        "savefig.dpi": 300,
    })


def plot_transient(exp_dir: Path, charts_dir: Path, t_per: float):
    df = pd.read_csv(exp_dir / "transient_trajectories.csv", sep=";")
    t = df["t_min"].to_numpy()

    p_cols = [c for c in df.columns if c.startswith("p_run")]
    l_cols = [c for c in df.columns if c.startswith("L_run")]

    fig, (ax1, ax2) = plt.subplots(2, 1, figsize=(9.5, 7.8), sharex=True)
    colors = plt.cm.tab10(np.linspace(0, 0.55, len(p_cols)))

    for idx, col in enumerate(p_cols):
        ax1.plot(t, df[col] / 1000.0, color=colors[idx], linewidth=1.4, alpha=0.88, label=f"Прогін {idx + 1}")
    ax1.axvline(t_per, color="#C62828", linestyle="--", linewidth=1.6, label=f"T_пер = {int(round(t_per))} хв")
    y1_min, y1_max = ax1.get_ylim()
    ax1.annotate(
        f"T_пер = {int(round(t_per))} хв",
        xy=(t_per, y1_min + (y1_max - y1_min) * 0.55),
        xytext=(t_per + 650, y1_min + (y1_max - y1_min) * 0.42),
        color="#B71C1C",
        fontweight="bold",
        bbox=dict(boxstyle="round,pad=0.3", fc="#FFF8E1", ec="#C62828", lw=0.9),
        arrowprops=dict(arrowstyle="->", color="#C62828", lw=1.3),
    )
    ax1.set_ylabel("Річний прибуток p, тис. грн/рік")
    ax1.set_title("Динаміка виходу оцінок моделі на стаціонарний режим (N = 16, α = 0,10)")
    ax1.yaxis.set_major_formatter(comma_fmt(0))
    ax1.grid(True, linestyle=":", alpha=0.6)
    ax1.legend(loc="lower right", ncol=4, frameon=True)

    for idx, col in enumerate(l_cols):
        ax2.plot(t, df[col], color=colors[idx], linewidth=1.4, alpha=0.88, label=f"Прогін {idx + 1}")
    ax2.axvline(t_per, color="#C62828", linestyle="--", linewidth=1.6, label=f"T_пер = {int(round(t_per))} хв")
    ax2.set_xlabel("Модельний час t, хв")
    ax2.set_ylabel("Середня довжина черги L, од.")
    ax2.xaxis.set_major_formatter(comma_fmt(0))
    ax2.yaxis.set_major_formatter(comma_fmt(1))
    ax2.set_xlim(0, t.max())
    ax2.grid(True, linestyle=":", alpha=0.6)
    ax2.legend(loc="lower right", ncol=4, frameon=True)

    fig.tight_layout()
    fig.savefig(charts_dir / "fig_4_1_transient.png", dpi=300, bbox_inches="tight")
    plt.close(fig)


def plot_payback_vs_n(df: pd.DataFrame, charts_dir: Path):
    n = df["N"].to_numpy()
    t_mean = df["meanT"].to_numpy()
    t_ci = df["ciHalfT"].to_numpy()

    opt_idx = int(np.argmin(t_mean))
    n_opt = int(n[opt_idx])
    t_opt = float(t_mean[opt_idx])

    fig, ax = plt.subplots(figsize=(9.2, 5.2))
    ax.fill_between(n, t_mean - t_ci, t_mean + t_ci, color="#90CAF9", alpha=0.45, label="95% довірчий інтервал")
    ax.plot(n, t_mean, color="#1565C0", linewidth=2.0, marker="o", markersize=4, label="Середній період окупності T(N)")
    ax.scatter([n_opt], [t_opt], color="#C62828", s=85, zorder=5, label=f"Оптимум: N* = {n_opt} од./добу")

    y_min, y_max = ax.get_ylim()
    ax.annotate(
        f"N* = {n_opt} од./добу\nT = {t_opt:.4f} року".replace(".", ","),
        xy=(n_opt, t_opt),
        xytext=(min(n_opt + 7, 50), t_opt + (y_max - y_min) * 0.16),
        fontsize=10.5,
        fontweight="bold",
        color="#B71C1C",
        bbox=dict(boxstyle="round,pad=0.35", fc="#FFF8E1", ec="#C62828", lw=1.0),
        arrowprops=dict(arrowstyle="->", color="#C62828", lw=1.4),
    )

    ax.set_title("Залежність періоду окупності T від добової кількості рекламних пауз N")
    ax.set_xlabel("Кількість рекламних пауз за добу N, од./добу")
    ax.set_ylabel("Період окупності T, роки")
    ax.xaxis.set_major_formatter(comma_fmt(0))
    ax.yaxis.set_major_formatter(comma_fmt(2))
    ax.set_xlim(11.5, 64.5)
    ax.grid(True, linestyle=":", alpha=0.6)
    ax.legend(loc="upper left", frameon=True)

    fig.tight_layout()
    fig.savefig(charts_dir / "fig_4_2_payback_vs_N.png", dpi=300, bbox_inches="tight")
    plt.close(fig)


def plot_profit_vs_n(df: pd.DataFrame, charts_dir: Path):
    n = df["N"].to_numpy()
    p_mln = df["meanP"].to_numpy() / 1_000_000.0
    ci_mln = df["ciHalfP"].to_numpy() / 1_000_000.0

    opt_idx = int(np.argmin(df["meanT"].to_numpy()))
    n_opt = int(n[opt_idx])
    p_opt = float(p_mln[opt_idx])

    fig, ax = plt.subplots(figsize=(9.2, 5.2))
    ax.fill_between(n, p_mln - ci_mln, p_mln + ci_mln, color="#A5D6A7", alpha=0.45, label="95% довірчий інтервал")
    ax.plot(n, p_mln, color="#2E7D32", linewidth=2.0, marker="s", markersize=4, label="Середній річний прибуток p(N)")
    ax.scatter([n_opt], [p_opt], color="#C62828", s=85, zorder=5, label=f"Максимум: N* = {n_opt} од./добу")

    y_min, y_max = ax.get_ylim()
    ax.annotate(
        f"N* = {n_opt} од./добу\np = {p_opt:.3f} млн грн/рік".replace(".", ","),
        xy=(n_opt, p_opt),
        xytext=(19, p_opt - (y_max - y_min) * 0.34),
        fontsize=10.5,
        fontweight="bold",
        color="#B71C1C",
        bbox=dict(boxstyle="round,pad=0.35", fc="#FFF8E1", ec="#C62828", lw=1.0),
        arrowprops=dict(arrowstyle="->", color="#C62828", lw=1.4),
    )

    ax.set_title("Залежність річного прибутку p від добової кількості рекламних пауз N")
    ax.set_xlabel("Кількість рекламних пауз за добу N, од./добу")
    ax.set_ylabel("Річний прибуток p, млн грн/рік")
    ax.xaxis.set_major_formatter(comma_fmt(0))
    ax.yaxis.set_major_formatter(comma_fmt(2))
    ax.set_xlim(11.5, 64.5)
    ax.grid(True, linestyle=":", alpha=0.6)
    ax.legend(loc="lower left", frameon=True)

    fig.tight_layout()
    fig.savefig(charts_dir / "fig_4_3_profit_vs_N.png", dpi=300, bbox_inches="tight")
    plt.close(fig)


def plot_structure_vs_n(df: pd.DataFrame, charts_dir: Path):
    n = df["N"].to_numpy()
    opt_idx = int(np.argmin(df["meanT"].to_numpy()))
    n_opt = int(n[opt_idx])

    fig, ax = plt.subplots(figsize=(9.5, 5.4))
    ax.plot(n, df["meanP25"], color="#2E7D32", linewidth=2.0, label="Повні з черги P25, од.")
    ax.plot(n, df["meanP26"], color="#1565C0", linewidth=2.0, label="Часткові (обрізані) з черги P26, од.")
    ax.plot(n, df["meanP16"], color="#E65100", linewidth=2.0, linestyle="-.", label="Застарілі (втрачені) P16, од.")
    ax.plot(n, df["meanP23P24"], color="#6A1B9A", linewidth=1.8, linestyle="--", label="Негайні поза чергою P23+P24, од.")

    ax.axvline(n_opt, color="#C62828", linestyle=":", linewidth=1.7, label=f"Оптимум N* = {n_opt} од./добу")

    ax.set_title("Структура обслуговування рекламних повідомлень за 30 діб залежно від N")
    ax.set_xlabel("Кількість рекламних пауз за добу N, од./добу")
    ax.set_ylabel("Кількість заявок за інтервал T_мод, од.")
    ax.xaxis.set_major_formatter(comma_fmt(0))
    ax.yaxis.set_major_formatter(comma_fmt(0))
    ax.set_xlim(11.5, 64.5)
    ax.grid(True, linestyle=":", alpha=0.6)
    ax.legend(loc="upper left", frameon=True)

    fig.tight_layout()
    fig.savefig(charts_dir / "fig_4_4_structure_vs_N.png", dpi=300, bbox_inches="tight")
    plt.close(fig)


def main():
    setup_matplotlib()
    exp_dir = resolve_experiments_dir()
    charts_dir = exp_dir / "charts"
    charts_dir.mkdir(parents=True, exist_ok=True)

    t_per = compute_recommended_t_per(exp_dir / "transient_trajectories.csv")
    df_opt = pd.read_csv(exp_dir / "optimization_all_N.csv", sep=";")

    plot_transient(exp_dir, charts_dir, t_per)
    plot_payback_vs_n(df_opt, charts_dir)
    plot_profit_vs_n(df_opt, charts_dir)
    plot_structure_vs_n(df_opt, charts_dir)
    print(f"Згенеровано 4 графіки у {charts_dir}")


if __name__ == "__main__":
    main()
