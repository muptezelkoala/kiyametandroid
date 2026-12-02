package com.winlator.contentdialog;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.view.View;
import android.widget.TextView;

import com.winlator.R;

public class AboutDialog extends ContentDialog {
    public AboutDialog(Context context) {
        super(context, R.layout.about_dialog);
        findViewById(R.id.LLBottomBar).setVisibility(View.GONE);

        try {
            final PackageInfo pInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);

            TextView tvWebpage = findViewById(R.id.TVWebpage);
            tvWebpage.setText(Html.fromHtml("<a href=\"https://github.com/brunodev85/winlator\">github.com/brunodev85/winlator</a>", Html.FROM_HTML_MODE_LEGACY));
            tvWebpage.setMovementMethod(LinkMovementMethod.getInstance());

            ((TextView)findViewById(R.id.TVAppVersion)).setText(context.getString(R.string.version)+" "+pInfo.versionName);

            String creditsAndThirdPartyAppsHTML = String.join("<br />",
                "Bu uygulama, LGPL-2.1 lisanslı <a href=\"https://github.com/brunodev85/winlator\">Winlator</a> (brunodev85) projesinin değiştirilmiş bir sürümüdür.",
                "Oyun dosyaları uygulamaya dahil değildir; resmi launcher kullanıcının onayıyla resmi siteden indirilir.",
                "",
                "Winlator, Vortek, Gladio (<a href=\"https://github.com/brunodev85\">brunodev85</a>) — LGPL-2.1",
                "GLIBC yamaları (<a href=\"https://github.com/termux-pacman/glibc-packages\">Termux Pacman</a>) — LGPL-2.1",
                "Wine (<a href=\"https://www.winehq.org\">winehq.org</a>) — LGPL-2.1",
                "Box64 (<a href=\"https://github.com/ptitSeb/box64\">ptitSeb</a>) — MIT",
                "Mesa / VirGL (<a href=\"https://www.mesa3d.org\">mesa3d.org</a>) — MIT",
                "DXVK (<a href=\"https://github.com/doitsujin/dxvk\">doitsujin/dxvk</a>) — zlib",
                "PulseAudio, ALSA — LGPL-2.1",
                "zstd-jni — BSD-2-Clause; Apache Commons Compress, AndroidX — Apache-2.0; XZ for Java — kamu malı",
                "",
                "Tam lisans metinleri: kaynak deposundaki LICENSE ve THIRD_PARTY_NOTICES dosyaları."
            );

            TextView tvCreditsAndThirdPartyApps = findViewById(R.id.TVCreditsAndThirdPartyApps);
            tvCreditsAndThirdPartyApps.setText(Html.fromHtml(creditsAndThirdPartyAppsHTML, Html.FROM_HTML_MODE_LEGACY));
            tvCreditsAndThirdPartyApps.setMovementMethod(LinkMovementMethod.getInstance());
        }
        catch (PackageManager.NameNotFoundException e) {}
    }
}
