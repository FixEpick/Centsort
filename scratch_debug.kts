import com.centsort.app.data.bankimport.MerchantNormalizer
fun main() {
    println(MerchantNormalizer.normalize("ИП ИВАНОВ И.И."))
    println(MerchantNormalizer.normalize("IP GALAYKO ANDREY..."))
    println(MerchantNormalizer.normalize("Перевод СБП"))
}
