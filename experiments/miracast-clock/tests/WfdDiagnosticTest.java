package com.liquidglasstv.receiver;

final class WfdDiagnosticTest {
    public static void main(String[] args){
        check(WfdDiagnostic.unavailable().contains("Не удалось подтвердить"));
        check(WfdDiagnostic.describe(false,1,true).contains("Не удалось подтвердить"));
        check(WfdDiagnostic.describe(true,0,true).contains("Не удалось подтвердить"));
        check(WfdDiagnostic.describe(true,2,true).contains("Не удалось подтвердить"));
        check(WfdDiagnostic.describe(true,1,false).contains("Система объявляет роль"));
        check(WfdDiagnostic.describe(true,3,true).contains("Система объявляет роль"));
        check(WfdDiagnostic.describe(true,99,true).contains("Неизвестная роль"));
        check(WfdDiagnostic.describe(true,1,false).contains("Доступность сеанса: нет"));
        check(WfdDiagnostic.permission(false,false,0,false).contains("не обнаружено"));
        check(WfdDiagnostic.permission(true,true,0x8000000,false).contains("signature, flags=0x8000000; наш APK: не предоставлено"));
        check(WfdDiagnostic.permission(true,false,0,true).contains("наш APK: предоставлено"));
        System.out.println("PASS 11 WFD diagnostic role/permission tests");
    }
    private static void check(boolean value){if(!value)throw new AssertionError();}
}
