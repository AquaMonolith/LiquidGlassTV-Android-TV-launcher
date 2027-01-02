package com.liquidglasstv.receiver;

/** UI projection of public WFD role and boolean flags. No device identities. */
final class WfdDiagnostic {
    static String unavailable(){
        return "Не удалось подтвердить поддержку Miracast: Wi-Fi Display не объявлен системой сейчас. Это не доказывает отсутствие поддержки в прошивке.";
    }
    static String permission(boolean present,boolean signature,int flags,boolean ownGranted){
        if(!present)return "Разрешение CONFIGURE_WIFI_DISPLAY: не обнаружено системой (объявление WFD не проверено).";
        return "Разрешение CONFIGURE_WIFI_DISPLAY: "+(signature?"signature":"другой базовый тип")+
            ", flags=0x"+Integer.toHexString(flags)+"; наш APK: "+(ownGranted?"предоставлено":"не предоставлено")+
            ". Разрешение не запрашивается, статус только прочитан.";
    }
    static String describe(boolean enabled,int type,boolean available){
        String role;
        switch(type){
            case 0: role="Источник (Source)";break;
            case 1: role="Основной приёмник (Primary Sink)";break;
            case 2: role="Дополнительный приёмник (Secondary Sink)";break;
            case 3: role="Источник или основной приёмник (Source / Primary Sink)";break;
            default: role="Неизвестная роль";break;
        }
        String report="Wi-Fi Display: "+(enabled?"включён":"выключен")+"\nРоль: "+role+
                "\nДоступность сеанса: "+(available?"да":"нет")+"\n\n";
        if(enabled&&(type==1||type==3))
            return report+"Система объявляет роль основного приёмника. Реальное подключение и возможность использовать эту роль сторонним приложением ещё не подтверждены.";
        return report+"Не удалось подтвердить поддержку основного приёмника Miracast. Роль может меняться в штатном приложении прошивки.";
    }
}
