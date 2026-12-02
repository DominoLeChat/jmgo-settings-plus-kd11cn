.class public final Lcom/jmgo/setting/recovery/AutoRestore;
.super Ljava/lang/Object;
.source "AutoRestore.java"

# L2: automatic re-enable of "AI Dynamic Black Level 2.0" (DLP 0x380) after the FIRMWARE switched it off
# because of VRR / high frame rate / low latency. State machine on a private worker thread (tag AutoRestore).
# Never touches the iris (0x214), Contrast Auto (0x3b1), AI positioning, motors, lasers, fan or thresholds.
# The only write is the normal AI DBL 2.0 command (BrightnessData.setDynamicBlack(1)), same as the toggle.


# static fields
.field private static ctx:Landroid/content/Context;

.field private static sp:Landroid/content/SharedPreferences;

.field private static handler:Landroid/os/Handler;

.field private static started:Z

.field private static want:I

.field private static auto:I

.field private static lastDbl:I

.field private static lastIris:I

.field private static pend:I

.field private static stable:I

.field private static tries:I

.field private static rest:I

.field private static snapL:I

.field private static snapN:I

.field private static lastPaused:I


# direct methods
.method static constructor <clinit>()V
    .locals 2

    const/4 v0, -0x1

    sput v0, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    sput v0, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    sput v0, Lcom/jmgo/setting/recovery/AutoRestore;->lastIris:I

    return-void
.end method

.method private constructor <init>()V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method static i(Ljava/lang/String;)V
    .locals 3

    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    invoke-virtual {v0, p0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    const-string v1, " [want="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    sget v1, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " auto="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    sget v1, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " lastDbl="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    sget v1, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, " lastIris="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    sget v1, Lcom/jmgo/setting/recovery/AutoRestore;->lastIris:I

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v1, "]"

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    const-string v2, "AutoRestore"

    invoke-static {v2, v0}, Landroid/util/Log;->i(Ljava/lang/String;Ljava/lang/String;)I

    return-void
.end method

.method static iM(Ljava/lang/String;I)V
    .locals 2

    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    invoke-virtual {v0, p0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    const-string v1, " conditions(1=VRR,2=highFrameRate,4=lowLatency,8=officeOverlap,16=unreadable)="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-static {v0}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    return-void
.end method

.method static save()V
    .locals 3

    sget-object v0, Lcom/jmgo/setting/recovery/AutoRestore;->sp:Landroid/content/SharedPreferences;

    if-nez v0, :cond_0

    return-void

    :cond_0
    invoke-interface {v0}, Landroid/content/SharedPreferences;->edit()Landroid/content/SharedPreferences$Editor;

    move-result-object v0

    const-string v1, "want"

    sget v2, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences$Editor;->putInt(Ljava/lang/String;I)Landroid/content/SharedPreferences$Editor;

    move-result-object v0

    const-string v1, "auto"

    sget v2, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences$Editor;->putInt(Ljava/lang/String;I)Landroid/content/SharedPreferences$Editor;

    move-result-object v0

    const-string v1, "lastDbl"

    sget v2, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences$Editor;->putInt(Ljava/lang/String;I)Landroid/content/SharedPreferences$Editor;

    move-result-object v0

    const-string v1, "lastIris"

    sget v2, Lcom/jmgo/setting/recovery/AutoRestore;->lastIris:I

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences$Editor;->putInt(Ljava/lang/String;I)Landroid/content/SharedPreferences$Editor;

    move-result-object v0

    const-string v1, "snapL"

    sget v2, Lcom/jmgo/setting/recovery/AutoRestore;->snapL:I

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences$Editor;->putInt(Ljava/lang/String;I)Landroid/content/SharedPreferences$Editor;

    move-result-object v0

    const-string v1, "snapN"

    sget v2, Lcom/jmgo/setting/recovery/AutoRestore;->snapN:I

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences$Editor;->putInt(Ljava/lang/String;I)Landroid/content/SharedPreferences$Editor;

    move-result-object v0

    invoke-interface {v0}, Landroid/content/SharedPreferences$Editor;->apply()V

    return-void
.end method

.method static load()V
    .locals 3

    sget-object v0, Lcom/jmgo/setting/recovery/AutoRestore;->sp:Landroid/content/SharedPreferences;

    const-string v1, "want"

    const/4 v2, -0x1

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences;->getInt(Ljava/lang/String;I)I

    move-result v1

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    const-string v1, "auto"

    const/4 v2, 0x0

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences;->getInt(Ljava/lang/String;I)I

    move-result v1

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    const-string v1, "lastDbl"

    const/4 v2, -0x1

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences;->getInt(Ljava/lang/String;I)I

    move-result v1

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    const-string v1, "lastIris"

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences;->getInt(Ljava/lang/String;I)I

    move-result v1

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->lastIris:I

    const-string v1, "snapL"

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences;->getInt(Ljava/lang/String;I)I

    move-result v1

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->snapL:I

    const-string v1, "snapN"

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences;->getInt(Ljava/lang/String;I)I

    move-result v1

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->snapN:I

    return-void
.end method

.method static dlpGet(I)I
    .locals 2

    sget-object v0, Lcom/jmgo/setting/recovery/AutoRestore;->ctx:Landroid/content/Context;

    invoke-static {v0}, Lcom/jmgo/systemlibrary/projector/ApiDlpManager;->getInstance(Landroid/content/Context;)Lcom/jmgo/systemlibrary/projector/ApiDlpManager;

    move-result-object v0

    invoke-virtual {v0, p0}, Lcom/jmgo/systemlibrary/projector/ApiDlpManager;->get(I)I

    move-result v1

    return v1
.end method

# Bitmask of the conditions that make the firmware switch AI DBL off (and the UI grey it out). 0 = all clear.
.method static cond()I
    .locals 5

    const/4 v0, 0x0

    :try_start_0
    sget-object v1, Lcom/jmgo/setting/recovery/AutoRestore;->ctx:Landroid/content/Context;

    invoke-static {v1}, Lcom/jmgo/systemlibrary/tv/ApiTVManager;->getInstance(Landroid/content/Context;)Lcom/jmgo/systemlibrary/tv/ApiTVManager;

    move-result-object v2

    invoke-virtual {v2}, Lcom/jmgo/systemlibrary/tv/ApiTVManager;->getVrrMode()I

    move-result v2

    const/4 v3, 0x1

    if-ne v2, v3, :cond_0

    or-int/lit8 v0, v0, 0x1

    :cond_0
    invoke-static {v1}, Lcom/jmgo/systemlibrary/tv/ApiPictureManager;->getInstance(Landroid/content/Context;)Lcom/jmgo/systemlibrary/tv/ApiPictureManager;

    move-result-object v2

    invoke-virtual {v2}, Lcom/jmgo/systemlibrary/tv/ApiPictureManager;->getAutoHighRefreshRate()I

    move-result v4

    if-ne v4, v3, :cond_1

    or-int/lit8 v0, v0, 0x2

    :cond_1
    const/16 v4, 0x40f

    const/4 v1, -0x1

    invoke-static {v4, v1}, Lcom/jmgo/setting/recovery/OemSoundBinderClient;->getTvValue(II)I

    move-result v4

    if-ne v4, v3, :cond_2

    or-int/lit8 v0, v0, 0x4

    :cond_2
    invoke-virtual {v2}, Lcom/jmgo/systemlibrary/tv/ApiPictureManager;->getPictureMode()Lcom/jmgo/systemlibrary/tv/ApiPictureManager$SYSTEM_PICTURE_MODE;

    move-result-object v4

    sget-object v1, Lcom/jmgo/systemlibrary/tv/ApiPictureManager$SYSTEM_PICTURE_MODE;->OFFICEOVERLAP:Lcom/jmgo/systemlibrary/tv/ApiPictureManager$SYSTEM_PICTURE_MODE;

    if-ne v4, v1, :cond_3

    or-int/lit8 v0, v0, 0x8

    :cond_3
    :try_end_0
    .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

    return v0

    :catch_0
    move-exception v1

    const-string v1, "cond() read failed -> treated as blocked"

    invoke-static {v1}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    or-int/lit8 v0, v0, 0x10

    return v0
.end method

.method static restoreWrite()V
    .locals 3

    sget-object v0, Lcom/jmgo/setting/data/video/brightness/BrightnessData;->Companion:Lcom/jmgo/setting/data/video/brightness/BrightnessData$Companion;

    sget-object v1, Lcom/jmgo/setting/recovery/AutoRestore;->ctx:Landroid/content/Context;

    invoke-virtual {v0, v1}, Lcom/jmgo/setting/data/video/brightness/BrightnessData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/brightness/BrightnessData;

    move-result-object v0

    const/4 v2, 0x1

    invoke-virtual {v0, v2}, Lcom/jmgo/setting/data/video/brightness/BrightnessData;->setDynamicBlack(I)V

    return-void
.end method

# Called on the worker thread after a manual toggle of the AI DBL 2.0 switch in the UI.
.method static applyUser(I)V
    .locals 3

    const/4 v0, 0x0

    if-eqz p0, :cond_0

    const/4 v0, 0x1

    :cond_0
    sput v0, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    sput v0, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    const/4 v1, 0x0

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->pend:I

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->tries:I

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->rest:I

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->save()V

    const-string v2, "user toggled AI DBL 2.0 in the UI: user choice updated, no automatic restore pending"

    invoke-static {v2}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    return-void
.end method

# Public hook: call AFTER the UI wrote AI DBL 2.0 (0 = off, 1 = on).
.method public static userSet(I)V
    .locals 2

    :try_start_0
    sget-object v0, Lcom/jmgo/setting/recovery/AutoRestore;->handler:Landroid/os/Handler;

    if-nez v0, :cond_0

    return-void

    :cond_0
    new-instance v1, Lcom/jmgo/setting/recovery/AutoRestore$Set;

    invoke-direct {v1, p0}, Lcom/jmgo/setting/recovery/AutoRestore$Set;-><init>(I)V

    invoke-virtual {v0, v1}, Landroid/os/Handler;->post(Ljava/lang/Runnable;)Z
    :try_end_0
    .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

    return-void

    :catch_0
    move-exception v0

    return-void
.end method

.method static step()V
    .locals 8

    const/16 v0, 0x380

    invoke-static {v0}, Lcom/jmgo/setting/recovery/AutoRestore;->dlpGet(I)I

    move-result v1

    const/16 v0, 0x214

    invoke-static {v0}, Lcom/jmgo/setting/recovery/AutoRestore;->dlpGet(I)I

    move-result v2

    if-ltz v1, :cond_ret

    if-ltz v2, :cond_ret

    const/4 v0, 0x1

    if-eq v1, v0, :cond_n1

    const/4 v1, 0x0

    :cond_n1
    if-eq v2, v0, :cond_n2

    const/4 v2, 0x0

    :cond_n2
    # --- baseline (first run after install / data clear): current state = user's choice, nothing is restored
    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    const/4 v4, -0x1

    if-ne v3, v4, :cond_hasw

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    sput v2, Lcom/jmgo/setting/recovery/AutoRestore;->lastIris:I

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->save()V

    const-string v3, "baseline: first run, current AI DBL state taken as user choice (nothing will be restored for an option never enabled)"

    invoke-static {v3}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    return-void

    :cond_hasw
    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    if-ne v3, v4, :cond_hasl

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    sput v2, Lcom/jmgo/setting/recovery/AutoRestore;->lastIris:I

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->save()V

    return-void

    :cond_hasl
    # --- verification of a restore done on the previous tick
    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->rest:I

    if-eqz v3, :cond_norest

    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->rest:I

    if-ne v1, v0, :cond_restfail

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->tries:I

    sput v0, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    const-string v3, "restore verified: AI DBL 2.0 is on again"

    invoke-static {v3}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    goto :cond_norest

    :cond_restfail
    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->tries:I

    add-int/lit8 v3, v3, 0x1

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->tries:I

    const/4 v5, 0x3

    if-lt v3, v5, :cond_norest

    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->tries:I

    const-string v3, "restore did not stick after 3 attempts: giving up"

    invoke-static {v3}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    :cond_norest
    # --- iris (dynamic aperture) turned off: the firmware switches AI DBL off by design -> forget the choice
    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->lastIris:I

    if-ne v3, v0, :cond_noiris

    if-nez v2, :cond_noiris

    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->pend:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->tries:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->rest:I

    sput v2, Lcom/jmgo/setting/recovery/AutoRestore;->lastIris:I

    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->save()V

    const-string v3, "dynamic aperture turned off: firmware cuts AI DBL by design, user choice cleared, no restore"

    invoke-static {v3}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    return-void

    :cond_noiris
    sput v2, Lcom/jmgo/setting/recovery/AutoRestore;->lastIris:I

    # --- AI DBL changed since last tick, not through the UI
    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    if-eq v3, v1, :cond_nochg

    if-nez v1, :cond_turnedon

    sget v4, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    if-ne v4, v0, :cond_setlast

    const/4 v4, 0x4

    sput v4, Lcom/jmgo/setting/recovery/AutoRestore;->pend:I

    const/4 v4, 0x0

    sput v4, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    const-string v4, "AI DBL 2.0 went off without any UI action: looking for a blocking condition"

    invoke-static {v4}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    goto :cond_setlast

    :cond_turnedon
    sput v0, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    const/4 v4, 0x0

    sput v4, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    sput v4, Lcom/jmgo/setting/recovery/AutoRestore;->pend:I

    sput v4, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    sput v4, Lcom/jmgo/setting/recovery/AutoRestore;->tries:I

    if-eqz v2, :cond_ext

    const-string v4, "AI DBL 2.0 turned on while dynamic aperture is on (forced by the firmware): counted as active choice while the iris stays on"

    goto :goto_log

    :cond_ext
    const-string v4, "AI DBL 2.0 turned on outside this UI: counted as active choice"

    :goto_log
    invoke-static {v4}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    :cond_setlast
    sput v1, Lcom/jmgo/setting/recovery/AutoRestore;->lastDbl:I

    :cond_nochg
    # --- pending: was the switch-off caused by a known condition?
    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->pend:I

    if-eqz v3, :cond_nopend

    if-nez v1, :cond_clrpend

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->cond()I

    move-result v4

    and-int/lit8 v5, v4, 0xf

    if-eqz v5, :cond_nocause

    sput v0, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    const/4 v5, 0x0

    sput v5, Lcom/jmgo/setting/recovery/AutoRestore;->pend:I

    const/16 v5, 0x64

    invoke-static {v5}, Lcom/jmgo/setting/recovery/OemDlpBinderClient;->get(I)I

    move-result v5

    sput v5, Lcom/jmgo/setting/recovery/AutoRestore;->snapL:I

    const/16 v5, 0xdf

    invoke-static {v5}, Lcom/jmgo/setting/recovery/OemDlpBinderClient;->get(I)I

    move-result v5

    sput v5, Lcom/jmgo/setting/recovery/AutoRestore;->snapN:I

    const-string v5, "AI DBL 2.0 switched off by the firmware because of"

    invoke-static {v5, v4}, Lcom/jmgo/setting/recovery/AutoRestore;->iM(Ljava/lang/String;I)V

    goto :cond_nopend

    :cond_nocause
    add-int/lit8 v3, v3, -0x1

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->pend:I

    if-nez v3, :cond_nopend

    const-string v5, "no known blocking condition found: this switch-off is not restored automatically"

    invoke-static {v5}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    goto :cond_nopend

    :cond_clrpend
    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->pend:I

    :cond_nopend
    # --- restore decision
    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    if-ne v3, v0, :cond_nores

    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    if-ne v3, v0, :cond_nores

    if-eqz v1, :cond_off

    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    goto :cond_save

    :cond_off
    const/16 v3, 0x3b1

    invoke-static {v3}, Lcom/jmgo/setting/recovery/AutoRestore;->dlpGet(I)I

    move-result v3

    if-ne v3, v0, :cond_noca

    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    const-string v3, "Contrast Auto is on (later user choice, exclusive with AI DBL): automatic restore dropped"

    invoke-static {v3}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    goto :cond_save

    :cond_noca
    const/16 v3, 0x64

    invoke-static {v3}, Lcom/jmgo/setting/recovery/OemDlpBinderClient;->get(I)I

    move-result v3

    sget v4, Lcom/jmgo/setting/recovery/AutoRestore;->snapL:I

    if-ne v3, v4, :cond_chg

    const/16 v3, 0xdf

    invoke-static {v3}, Lcom/jmgo/setting/recovery/OemDlpBinderClient;->get(I)I

    move-result v3

    sget v4, Lcom/jmgo/setting/recovery/AutoRestore;->snapN:I

    if-eq v3, v4, :cond_nochgl

    :cond_chg
    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    const-string v3, "brightness settings changed while blocked (turning AI DBL on would override them): automatic restore dropped"

    invoke-static {v3}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    goto :cond_save

    :cond_nochgl
    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->cond()I

    move-result v4

    if-eqz v4, :cond_clear

    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    goto :cond_save

    :cond_clear
    sget v3, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    add-int/lit8 v3, v3, 0x1

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    const/4 v4, 0x2

    if-lt v3, v4, :cond_save

    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    sput v0, Lcom/jmgo/setting/recovery/AutoRestore;->rest:I

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->restoreWrite()V

    const-string v3, "all blocking conditions cleared and user choice is active: AI DBL 2.0 restored (normal command)"

    invoke-static {v3}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    goto :cond_save

    :cond_nores
    const/4 v3, 0x0

    sput v3, Lcom/jmgo/setting/recovery/AutoRestore;->stable:I

    :cond_save
    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->save()V

    :cond_ret
    return-void
.end method

.method static tick()V
    .locals 4

    :try_start_0
    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->step()V

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->syncUi()V
    :try_end_0
    .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

    goto :goto_0

    :catch_0
    move-exception v0

    invoke-static {v0}, Landroid/util/Log;->getStackTraceString(Ljava/lang/Throwable;)Ljava/lang/String;

    move-result-object v0

    const-string v1, "AutoRestore"

    invoke-static {v1, v0}, Landroid/util/Log;->e(Ljava/lang/String;Ljava/lang/String;)I

    :goto_0
    sget-object v0, Lcom/jmgo/setting/recovery/AutoRestore;->handler:Landroid/os/Handler;

    new-instance v1, Lcom/jmgo/setting/recovery/AutoRestore$Tick;

    invoke-direct {v1}, Lcom/jmgo/setting/recovery/AutoRestore$Tick;-><init>()V

    const-wide/16 v2, 0x5dc

    invoke-virtual {v0, v1, v2, v3}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z

    return-void
.end method

# True while AI DBL 2.0 is switched off BY A BLOCKING CONDITION (VRR / high refresh rate / low latency / office overlap)
# and the AutoRestore memory says "ON" (a restore is pending). Manual OFF (want=0) or a dropped restore (auto=0) => false.
.method public static pausedOn()Z
    .locals 2

    sget v0, Lcom/jmgo/setting/recovery/AutoRestore;->want:I

    const/4 v1, 0x1

    if-ne v0, v1, :cond_no

    sget v0, Lcom/jmgo/setting/recovery/AutoRestore;->auto:I

    if-ne v0, v1, :cond_no

    return v1

    :cond_no
    const/4 v0, 0x0

    return v0
.end method

# When the "paused ON" state changes, ask the Settings UI to redraw (read-only refresh, same LiveData refresh the app already uses).
.method static syncUi()V
    .locals 4

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->pausedOn()Z

    move-result v0

    sget v1, Lcom/jmgo/setting/recovery/AutoRestore;->lastPaused:I

    if-eqz v0, :cond_zero

    const/4 v2, 0x1

    goto :goto_cmp

    :cond_zero
    const/4 v2, 0x0

    :goto_cmp
    if-ne v1, v2, :cond_chg

    return-void

    :cond_chg
    sput v2, Lcom/jmgo/setting/recovery/AutoRestore;->lastPaused:I

    sget-object v1, Lcom/jmgo/setting/recovery/AutoRestore;->ctx:Landroid/content/Context;

    if-nez v1, :cond_ctx

    return-void

    :cond_ctx
    if-eqz v0, :cond_off

    const-string v3, "AI DBL 2.0 icon: shown as ON (greyed) while blocked, user choice is ON"

    goto :goto_log

    :cond_off
    const-string v3, "AI DBL 2.0 icon: back to its real state"

    :goto_log
    invoke-static {v3}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V

    sget-object v3, Lcom/jmgo/setting/data/video/VideoCompData;->Companion:Lcom/jmgo/setting/data/video/VideoCompData$Companion;

    invoke-virtual {v3, v1}, Lcom/jmgo/setting/data/video/VideoCompData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/VideoCompData;

    move-result-object v3

    invoke-virtual {v3}, Lcom/jmgo/setting/data/video/VideoCompData;->updateUI()V

    return-void
.end method

# Called once from App.onCreate (main process).
.method public static start(Landroid/content/Context;)V
    .locals 5

    :try_start_0
    sget-boolean v0, Lcom/jmgo/setting/recovery/AutoRestore;->started:Z

    if-eqz v0, :cond_0

    return-void

    :cond_0
    const/4 v0, 0x1

    sput-boolean v0, Lcom/jmgo/setting/recovery/AutoRestore;->started:Z

    invoke-virtual {p0}, Landroid/content/Context;->getApplicationContext()Landroid/content/Context;

    move-result-object v1

    if-nez v1, :cond_1

    move-object v1, p0

    :cond_1
    sput-object v1, Lcom/jmgo/setting/recovery/AutoRestore;->ctx:Landroid/content/Context;

    const-string v2, "k6_autorestore_v1"

    const/4 v3, 0x0

    invoke-virtual {v1, v2, v3}, Landroid/content/Context;->getSharedPreferences(Ljava/lang/String;I)Landroid/content/SharedPreferences;

    move-result-object v2

    sput-object v2, Lcom/jmgo/setting/recovery/AutoRestore;->sp:Landroid/content/SharedPreferences;

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->load()V

    new-instance v2, Landroid/os/HandlerThread;

    const-string v3, "AutoRestore"

    invoke-direct {v2, v3}, Landroid/os/HandlerThread;-><init>(Ljava/lang/String;)V

    invoke-virtual {v2}, Ljava/lang/Thread;->start()V

    invoke-virtual {v2}, Landroid/os/HandlerThread;->getLooper()Landroid/os/Looper;

    move-result-object v2

    new-instance v3, Landroid/os/Handler;

    invoke-direct {v3, v2}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V

    sput-object v3, Lcom/jmgo/setting/recovery/AutoRestore;->handler:Landroid/os/Handler;

    new-instance v2, Lcom/jmgo/setting/recovery/AutoRestore$Tick;

    invoke-direct {v2}, Lcom/jmgo/setting/recovery/AutoRestore$Tick;-><init>()V

    const-wide/16 v0, 0xbb8

    invoke-virtual {v3, v2, v0, v1}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z

    const-string v0, "started (AI DBL 2.0 auto-restore, state loaded from storage)"

    invoke-static {v0}, Lcom/jmgo/setting/recovery/AutoRestore;->i(Ljava/lang/String;)V
    :try_end_0
    .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

    return-void

    :catch_0
    move-exception v0

    const-string v1, "AutoRestore"

    const-string v2, "start failed"

    invoke-static {v1, v2, v0}, Landroid/util/Log;->e(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)I

    return-void
.end method
