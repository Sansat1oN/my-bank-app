import org.springframework.cloud.contract.spec.Contract

Contract.make {
    request {
        method POST()
        url '/internal/accounts/cash'
        headers {
            contentType(applicationJson())
            header 'Authorization', value(consumer(regex('Bearer [^ ]+')), producer('Bearer cash-token'))
        }
        body(login: 'andrey', action: 'WITHDRAW', amount: 12.34)
    }
    response {
        status 200
        headers {
            contentType(applicationJson())
        }
        body(balance: 87.66)
    }
}
