.class public final Lcom/jmgo/setting/recovery/GamingMode;
.super Ljava/lang/Object;
.source "GamingMode.java"

# Remote-button shortcut "Gaming mode ON/OFF".
# Uses the same calls as the Settings switches (LowLatencyData / AisrData), in the order the firmware needs.
# Trace tag: GamingMode.

# static fields
.field public static final ACTION:Ljava/lang/String; = "GAMING_MODE_TOGGLE"

.field public static final PSEUDO:Ljava/lang/String; = "__quick.gaming_mode__"

.field static volatile busy:Z

.field static volatile forced:I = -0x1


# direct methods
.method private constructor <init>()V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method static i(Ljava/lang/String;)V
    .locals 1

    const-string v0, "GamingMode"

    invoke-static {v0, p0}, Landroid/util/Log;->i(Ljava/lang/String;Ljava/lang/String;)I

    return-void
.end method

.method static pause(J)V
    .locals 1

    :try_start_0
    invoke-static {p0, p1}, Ljava/lang/Thread;->sleep(J)V
    :try_end_0
    .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

    return-void

    :catch_0
    move-exception v0

    return-void
.end method

.method public static isBusy()Z
    .locals 1

    sget-boolean v0, Lcom/jmgo/setting/recovery/GamingMode;->busy:Z

    return v0
.end method

# Explicit target for remote control (Home Assistant): 1 = ON, 0 = OFF. Returns 1 if started, 0 if busy.
.method public static request(Landroid/content/Context;I)I
    .locals 2

    sget-boolean v0, Lcom/jmgo/setting/recovery/GamingMode;->busy:Z

    if-eqz v0, :cond_go

    const/4 v0, 0x0

    return v0

    :cond_go
    sput p1, Lcom/jmgo/setting/recovery/GamingMode;->forced:I

    const-string v0, "GAMING_MODE_TOGGLE"

    invoke-static {p0, v0}, Lcom/jmgo/setting/recovery/GamingMode;->dispatch(Landroid/content/Context;Ljava/lang/String;)Z

    const/4 v0, 0x1

    return v0
.end method

.method public static isAction(Ljava/lang/String;)Z
    .locals 1

    const-string v0, "GAMING_MODE_TOGGLE"

    invoke-virtual {v0, p0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v0

    return v0
.end method

.method public static dispatch(Landroid/content/Context;Ljava/lang/String;)Z
    .locals 4

    invoke-static {p1}, Lcom/jmgo/setting/recovery/GamingMode;->isAction(Ljava/lang/String;)Z

    move-result v0

    if-nez v0, :cond_go

    const/4 v0, 0x0

    return v0

    :cond_go
    sget-boolean v0, Lcom/jmgo/setting/recovery/GamingMode;->busy:Z

    if-eqz v0, :cond_run

    const-string v1, "ignored: the previous toggle is still running"

    invoke-static {v1}, Lcom/jmgo/setting/recovery/GamingMode;->i(Ljava/lang/String;)V

    const/4 v0, 0x1

    return v0

    :cond_run
    const/4 v0, 0x1

    sput-boolean v0, Lcom/jmgo/setting/recovery/GamingMode;->busy:Z

    invoke-virtual {p0}, Landroid/content/Context;->getApplicationContext()Landroid/content/Context;

    move-result-object v1

    if-nez v1, :cond_ctx

    move-object v1, p0

    :cond_ctx
    new-instance v2, Lcom/jmgo/setting/recovery/GamingMode$Run;

    invoke-direct {v2, v1}, Lcom/jmgo/setting/recovery/GamingMode$Run;-><init>(Landroid/content/Context;)V

    new-instance v3, Ljava/lang/Thread;

    invoke-direct {v3, v2}, Ljava/lang/Thread;-><init>(Ljava/lang/Runnable;)V

    invoke-virtual {v3}, Ljava/lang/Thread;->start()V

    return v0
.end method

# ---- readers (same getters as the Settings UI) ----
.method static rdVrr(Landroid/content/Context;)I
    .locals 1

    :try_start_0
    invoke-static {p0}, Lcom/jmgo/systemlibrary/tv/ApiTVManager;->getInstance(Landroid/content/Context;)Lcom/jmgo/systemlibrary/tv/ApiTVManager;

    move-result-object v0

    invoke-virtual {v0}, Lcom/jmgo/systemlibrary/tv/ApiTVManager;->getVrrMode()I

    move-result v0
    :try_end_0
    .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

    return v0

    :catch_0
    move-exception v0

    const/4 v0, -0x1

    return v0
.end method

.method static rdAllm(Landroid/content/Context;)I
    .locals 1

    :try_start_0
    invoke-static {p0}, Lcom/jmgo/systemlibrary/tv/ApiTVManager;->getInstance(Landroid/content/Context;)Lcom/jmgo/systemlibrary/tv/ApiTVManager;

    move-result-object v0

    invoke-virtual {v0}, Lcom/jmgo/systemlibrary/tv/ApiTVManager;->getAllmMode()I

    move-result v0
    :try_end_0
    .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

    return v0

    :catch_0
    move-exception v0

    const/4 v0, -0x1

    return v0
.end method

.method static rdHfr(Landroid/content/Context;)I
    .locals 1

    :try_start_0
    invoke-static {p0}, Lcom/jmgo/systemlibrary/tv/ApiPictureManager;->getInstance(Landroid/content/Context;)Lcom/jmgo/systemlibrary/tv/ApiPictureManager;

    move-result-object v0

    invoke-virtual {v0}, Lcom/jmgo/systemlibrary/tv/ApiPictureManager;->getAutoHighRefreshRate()I

    move-result v0
    :try_end_0
    .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

    return v0

    :catch_0
    move-exception v0

    const/4 v0, -0x1

    return v0
.end method

.method static rdTv(I)I
    .locals 2

    :try_start_0
    const/4 v0, -0x1

    invoke-static {p0, v0}, Lcom/jmgo/setting/recovery/OemSoundBinderClient;->getTvValue(II)I

    move-result v0
    :try_end_0
    .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

    return v0

    :catch_0
    move-exception v0

    const/4 v0, -0x1

    return v0
.end method

# ---- writers (same entry points as the Settings switches) ----
.method static setVrr(Landroid/content/Context;I)V
    .locals 2

    sget-object v0, Lcom/jmgo/setting/data/video/LowLatencyData;->Companion:Lcom/jmgo/setting/data/video/LowLatencyData$Companion;

    invoke-virtual {v0, p0}, Lcom/jmgo/setting/data/video/LowLatencyData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/LowLatencyData;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/jmgo/setting/data/video/LowLatencyData;->changeVrrMode(I)V

    return-void
.end method

.method static setAllm(Landroid/content/Context;I)V
    .locals 2

    sget-object v0, Lcom/jmgo/setting/data/video/LowLatencyData;->Companion:Lcom/jmgo/setting/data/video/LowLatencyData$Companion;

    invoke-virtual {v0, p0}, Lcom/jmgo/setting/data/video/LowLatencyData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/LowLatencyData;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/jmgo/setting/data/video/LowLatencyData;->changeAllmMode(I)V

    return-void
.end method

.method static setLevel(Landroid/content/Context;I)V
    .locals 2

    sget-object v0, Lcom/jmgo/setting/data/video/LowLatencyData;->Companion:Lcom/jmgo/setting/data/video/LowLatencyData$Companion;

    invoke-virtual {v0, p0}, Lcom/jmgo/setting/data/video/LowLatencyData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/LowLatencyData;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/jmgo/setting/data/video/LowLatencyData;->changeAutoLowLatencyLevel(I)V

    return-void
.end method

.method static setMode(Landroid/content/Context;I)V
    .locals 2

    sget-object v0, Lcom/jmgo/setting/data/video/LowLatencyData;->Companion:Lcom/jmgo/setting/data/video/LowLatencyData$Companion;

    invoke-virtual {v0, p0}, Lcom/jmgo/setting/data/video/LowLatencyData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/LowLatencyData;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/jmgo/setting/data/video/LowLatencyData;->changeAutoLowLatencyMode(I)V

    return-void
.end method

.method static setHfr(Landroid/content/Context;Z)V
    .locals 2

    sget-object v0, Lcom/jmgo/setting/data/video/AisrData;->Companion:Lcom/jmgo/setting/data/video/AisrData$Companion;

    invoke-virtual {v0, p0}, Lcom/jmgo/setting/data/video/AisrData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/AisrData;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/jmgo/setting/data/video/AisrData;->changeAutoRate(Z)V

    return-void
.end method

# ---- state ----
# ON  = VRR 1, high refresh rate 1, ALLM 1, auto low latency mode > 0 and level 2 (Ultra Speed)
.method static isOn(Landroid/content/Context;)Z
    .locals 3

    const/4 v1, 0x1

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdVrr(Landroid/content/Context;)I

    move-result v0

    if-ne v0, v1, :cond_no

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdHfr(Landroid/content/Context;)I

    move-result v0

    if-ne v0, v1, :cond_no

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdAllm(Landroid/content/Context;)I

    move-result v0

    if-ne v0, v1, :cond_no

    const/16 v0, 0x540

    invoke-static {v0}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v0

    if-lez v0, :cond_no

    const/16 v0, 0x541

    invoke-static {v0}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v0

    const/4 v2, 0x2

    if-ne v0, v2, :cond_no

    return v1

    :cond_no
    const/4 v0, 0x0

    return v0
.end method

# OFF = VRR 0, high refresh rate 0, ALLM 0, auto low latency mode 0 and low latency not active
.method static isOff(Landroid/content/Context;)Z
    .locals 2

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdVrr(Landroid/content/Context;)I

    move-result v0

    if-nez v0, :cond_no

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdHfr(Landroid/content/Context;)I

    move-result v0

    if-nez v0, :cond_no

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdAllm(Landroid/content/Context;)I

    move-result v0

    if-nez v0, :cond_no

    const/16 v0, 0x540

    invoke-static {v0}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v0

    if-nez v0, :cond_no

    const/16 v0, 0x40f

    invoke-static {v0}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v0

    if-gtz v0, :cond_no

    const/4 v0, 0x1

    return v0

    :cond_no
    const/4 v0, 0x0

    return v0
.end method

.method static state(Ljava/lang/String;Landroid/content/Context;)V
    .locals 3

    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    invoke-virtual {v0, p0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    const-string v1, ": vrr="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-static {p1}, Lcom/jmgo/setting/recovery/GamingMode;->rdVrr(Landroid/content/Context;)I

    move-result v1

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " highRefreshRate="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-static {p1}, Lcom/jmgo/setting/recovery/GamingMode;->rdHfr(Landroid/content/Context;)I

    move-result v1

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " allm="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-static {p1}, Lcom/jmgo/setting/recovery/GamingMode;->rdAllm(Landroid/content/Context;)I

    move-result v1

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " lowLatencyMode(0x540)="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    const/16 v2, 0x540

    invoke-static {v2}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v1

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " level(0x541)="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    const/16 v2, 0x541

    invoke-static {v2}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v1

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " active(0x40f)="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    const/16 v2, 0x40f

    invoke-static {v2}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v1

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " gameLowLatency(0x570)="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    const/16 v2, 0x570

    invoke-static {v2}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v1

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " aiDbl(0x380)="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    const/16 v2, 0x380

    invoke-static {v2}, Lcom/jmgo/setting/recovery/AutoRestore;->dlpGet(I)I

    move-result v1

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-static {v0}, Lcom/jmgo/setting/recovery/GamingMode;->i(Ljava/lang/String;)V

    return-void
.end method

.method static toast(Landroid/content/Context;Ljava/lang/String;)V
    .locals 3

    invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;

    move-result-object v0

    new-instance v1, Landroid/os/Handler;

    invoke-direct {v1, v0}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V

    new-instance v2, Lcom/jmgo/setting/recovery/QuickActionToastRunnable;

    invoke-direct {v2, p0, p1}, Lcom/jmgo/setting/recovery/QuickActionToastRunnable;-><init>(Landroid/content/Context;Ljava/lang/String;)V

    invoke-virtual {v1, v2}, Landroid/os/Handler;->post(Ljava/lang/Runnable;)Z

    return-void
.end method

# ---- ON: ALLM first (the firmware must close the game-mode low latency before enabling ALLM, which it refuses while VRR/HFR is on), then low latency, VRR, high refresh rate ----
.method static doOn(Landroid/content/Context;)V
    .locals 8

    const/4 v4, 0x1

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdVrr(Landroid/content/Context;)I

    move-result v0

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdHfr(Landroid/content/Context;)I

    move-result v1

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdAllm(Landroid/content/Context;)I

    move-result v2

    const/16 v3, 0x570

    invoke-static {v3}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v3

    if-eq v2, v4, :cond_noprelude

    if-lez v3, :cond_noprelude

    if-eq v0, v4, :cond_prelude

    if-ne v1, v4, :cond_noprelude

    :cond_prelude
    const-string v5, "prelude: ALLM is off, game low latency is on and VRR/high refresh rate is on: the firmware would refuse ALLM, so high refresh rate and VRR are switched off first"

    invoke-static {v5}, Lcom/jmgo/setting/recovery/GamingMode;->i(Ljava/lang/String;)V

    const/4 v5, 0x0

    invoke-static {p0, v5}, Lcom/jmgo/setting/recovery/GamingMode;->setHfr(Landroid/content/Context;Z)V

    const-wide/16 v5, 0x258

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    const/4 v5, 0x0

    invoke-static {p0, v5}, Lcom/jmgo/setting/recovery/GamingMode;->setVrr(Landroid/content/Context;I)V

    const-wide/16 v5, 0x2bc

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_noprelude
    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdAllm(Landroid/content/Context;)I

    move-result v2

    if-eq v2, v4, :cond_allm_ok

    invoke-static {p0, v4}, Lcom/jmgo/setting/recovery/GamingMode;->setAllm(Landroid/content/Context;I)V

    const-wide/16 v5, 0x190

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_allm_ok
    const/16 v5, 0x541

    invoke-static {v5}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v5

    const/4 v6, 0x2

    if-eq v5, v6, :cond_lvl_ok

    invoke-static {p0, v6}, Lcom/jmgo/setting/recovery/GamingMode;->setLevel(Landroid/content/Context;I)V

    const-wide/16 v5, 0x12c

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_lvl_ok
    const/16 v5, 0x540

    invoke-static {v5}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v5

    if-gtz v5, :cond_mode_ok

    const/4 v6, 0x2

    invoke-static {p0, v6}, Lcom/jmgo/setting/recovery/GamingMode;->setMode(Landroid/content/Context;I)V

    const-wide/16 v5, 0x12c

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_mode_ok
    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdVrr(Landroid/content/Context;)I

    move-result v0

    if-eq v0, v4, :cond_vrr_ok

    invoke-static {p0, v4}, Lcom/jmgo/setting/recovery/GamingMode;->setVrr(Landroid/content/Context;I)V

    const-wide/16 v5, 0x2bc

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_vrr_ok
    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdHfr(Landroid/content/Context;)I

    move-result v0

    if-eq v0, v4, :cond_hfr_ok

    invoke-static {p0, v4}, Lcom/jmgo/setting/recovery/GamingMode;->setHfr(Landroid/content/Context;Z)V

    const-wide/16 v5, 0x1f4

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_hfr_ok
    return-void
.end method

# ---- OFF: high refresh rate, VRR, ALLM, then low latency (the firmware refuses to close low latency while VRR/HFR is on) ----
.method static doOff(Landroid/content/Context;)V
    .locals 8

    const/4 v4, 0x1

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdVrr(Landroid/content/Context;)I

    move-result v0

    if-ne v0, v4, :cond_v

    const/4 v1, 0x0

    invoke-static {p0, v1}, Lcom/jmgo/setting/recovery/GamingMode;->setVrr(Landroid/content/Context;I)V

    const-wide/16 v5, 0x2bc

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_v
    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdHfr(Landroid/content/Context;)I

    move-result v0

    if-ne v0, v4, :cond_h

    const/4 v1, 0x0

    invoke-static {p0, v1}, Lcom/jmgo/setting/recovery/GamingMode;->setHfr(Landroid/content/Context;Z)V

    const-wide/16 v5, 0x258

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_h
    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdAllm(Landroid/content/Context;)I

    move-result v0

    if-ne v0, v4, :cond_a

    const/4 v1, 0x0

    invoke-static {p0, v1}, Lcom/jmgo/setting/recovery/GamingMode;->setAllm(Landroid/content/Context;I)V

    const-wide/16 v5, 0x190

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_a
    const/16 v0, 0x540

    invoke-static {v0}, Lcom/jmgo/setting/recovery/GamingMode;->rdTv(I)I

    move-result v0

    if-lez v0, :cond_m

    const/4 v1, 0x0

    invoke-static {p0, v1}, Lcom/jmgo/setting/recovery/GamingMode;->setMode(Landroid/content/Context;I)V

    const-wide/16 v5, 0x190

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_m
    const/4 v7, 0x0

    :goto_retry
    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdHfr(Landroid/content/Context;)I

    move-result v0

    if-ne v0, v4, :cond_done

    const/4 v0, 0x3

    if-ge v7, v0, :cond_done

    const-string v0, "retry: high refresh rate is still on after the OFF command, sending it again (VRR is off, the firmware accepts it now)"

    invoke-static {v0}, Lcom/jmgo/setting/recovery/GamingMode;->i(Ljava/lang/String;)V

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->rdVrr(Landroid/content/Context;)I

    move-result v0

    if-ne v0, v4, :cond_vrroff

    const/4 v1, 0x0

    invoke-static {p0, v1}, Lcom/jmgo/setting/recovery/GamingMode;->setVrr(Landroid/content/Context;I)V

    const-wide/16 v5, 0x2bc

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    :cond_vrroff
    const/4 v1, 0x0

    invoke-static {p0, v1}, Lcom/jmgo/setting/recovery/GamingMode;->setHfr(Landroid/content/Context;Z)V

    const-wide/16 v5, 0x320

    invoke-static {v5, v6}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    add-int/lit8 v7, v7, 0x1

    goto :goto_retry

    :cond_done
    return-void
.end method

# Runs on the worker thread.
.method static work(Landroid/content/Context;)V
    .locals 6

    const-string v0, "before"

    invoke-static {v0, p0}, Lcom/jmgo/setting/recovery/GamingMode;->state(Ljava/lang/String;Landroid/content/Context;)V

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->isOn(Landroid/content/Context;)Z

    move-result v0

    sget v1, Lcom/jmgo/setting/recovery/GamingMode;->forced:I

    const/4 v2, -0x1

    sput v2, Lcom/jmgo/setting/recovery/GamingMode;->forced:I

    if-eq v1, v2, :cond_nf

    const/4 v2, 0x1

    xor-int v0, v1, v2

    :cond_nf
    if-eqz v0, :cond_toon

    const-string v1, "button pressed: gaming mode is ON, switching OFF"

    invoke-static {v1}, Lcom/jmgo/setting/recovery/GamingMode;->i(Ljava/lang/String;)V

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->doOff(Landroid/content/Context;)V

    const/4 v1, 0x0

    goto :goto_after

    :cond_toon
    const-string v1, "button pressed: gaming mode is OFF or mixed, switching ON"

    invoke-static {v1}, Lcom/jmgo/setting/recovery/GamingMode;->i(Ljava/lang/String;)V

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->doOn(Landroid/content/Context;)V

    const/4 v1, 0x1

    :goto_after
    const-wide/16 v2, 0x5dc

    invoke-static {v2, v3}, Lcom/jmgo/setting/recovery/GamingMode;->pause(J)V

    const-string v2, "after"

    invoke-static {v2, p0}, Lcom/jmgo/setting/recovery/GamingMode;->state(Ljava/lang/String;Landroid/content/Context;)V

    if-eqz v1, :cond_chkoff

    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->isOn(Landroid/content/Context;)Z

    move-result v2

    const-string v3, "Gaming mode ON"

    goto :goto_res

    :cond_chkoff
    invoke-static {p0}, Lcom/jmgo/setting/recovery/GamingMode;->isOff(Landroid/content/Context;)Z

    move-result v2

    const-string v3, "Gaming mode OFF"

    :goto_res
    if-nez v2, :cond_toast

    new-instance v4, Ljava/lang/StringBuilder;

    invoke-direct {v4}, Ljava/lang/StringBuilder;-><init>()V

    invoke-virtual {v4, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    const-string v5, " (partial)"

    invoke-virtual {v4, v5}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v4}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v3

    const-string v4, "result: at least one setting is not at its target value (refused by the firmware or not applicable, e.g. low latency needs an HDMI source); see the state line above"

    invoke-static {v4}, Lcom/jmgo/setting/recovery/GamingMode;->i(Ljava/lang/String;)V

    :cond_toast
    invoke-static {v3}, Lcom/jmgo/setting/recovery/GamingMode;->i(Ljava/lang/String;)V

    invoke-static {p0, v3}, Lcom/jmgo/setting/recovery/GamingMode;->toast(Landroid/content/Context;Ljava/lang/String;)V

    return-void
.end method
